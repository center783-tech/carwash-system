package com.carwash.service.impl;

import com.carwash.constant.RedisKeyConstants;
import com.carwash.constant.RegexConstants;
import com.carwash.entity.Branch;
import com.carwash.entity.Member;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.MemberRepository;
import com.carwash.service.MailService;
import com.carwash.service.LoginAttemptService;
import com.carwash.service.BranchService;
import com.carwash.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class MemberServiceImpl implements MemberService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate stringRedisTemplate;
    private final MailService mailService;
    private final LoginAttemptService loginAttemptService;
    private final BranchService branchService;

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public Member register(Member member) {
        // 帳號、Email 都是「每間分店內」才不能重複，同一個 Email 可以在不同分店各註冊一次
        Long branchId = branchService.requireActive(member.getBranchId()).getId();
        member.setBranchId(branchId);
        if (memberRepository.existsByBranchIdAndUsername(branchId, member.getUsername())) {
            throw new BusinessException("帳號已被使用");
        }
        if (memberRepository.existsByBranchIdAndEmail(branchId, member.getEmail())) {
            throw new BusinessException("Email 已被註冊");
        }
        member.setPhone(normalizePhone(member.getPhone()));
        if (member.getPhone() == null) {
            throw new BusinessException("請填寫手機");
        }
        member.setPassword(passwordEncoder.encode(member.getPassword()));
        member.setStatus(1);
        return memberRepository.save(member);
    }

    @Override
    @Transactional(readOnly = true)
    public Member login(Long branchId, String username, String rawPassword) {
        Long branch = branchId == null ? Branch.DEFAULT_ID : branchId;
        String scope = LoginAttemptService.memberScope(branch);
        loginAttemptService.checkNotLocked(scope, username);
        Member member = memberRepository.findByBranchIdAndUsername(branch, username).orElse(null);
        // 帳號不存在也要計次，否則可以靠「有沒有被鎖」來探測帳號是否存在
        if (member == null || !passwordEncoder.matches(rawPassword, member.getPassword())) {
            loginAttemptService.recordFailure(scope, username);
            throw new BusinessException("帳號或密碼錯誤");
        }
        if (member.getStatus() == 0) {
            throw new BusinessException("此帳號已被停用");
        }
        loginAttemptService.reset(scope, username);
        return member;
    }

    @Override
    @Transactional(readOnly = true)
    public Member getById(Long id) {
        return memberRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Member", id));
    }

    @Override
    public Member updateProfile(Long id, Member updates) {
        Member member = getById(id);
        member.setRealName(updates.getRealName());
        member.setPhone(normalizePhone(updates.getPhone()));
        member.setAvatarUrl(updates.getAvatarUrl());
        return memberRepository.save(member);
    }

    /**
     * 手機統一存成 0912345678：去掉空白、橫線、括號後須符合 09 開頭共 10 碼；空白回傳 null（LINE 會員可先不填）。
     * 現場操作台用手機查會員，格式一致才查得到。
     */
    static String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("[\\s\\-()]", "");
        if (!digits.matches(RegexConstants.PHONE_REGEX)) {
            throw new BusinessException("手機格式不正確，請輸入 09 開頭的 10 碼數字");
        }
        return digits;
    }

    @Override
    @Transactional(readOnly = true)
    public void sendPasswordChangeCode(Long id) {
        Member member = getById(id);
        // LINE 自動建立的會員沒有 Email 也沒有自己設的密碼，只能用 LINE 登入
        if (member.getEmail() == null || member.getEmail().isBlank()) {
            throw new BusinessException("此帳號使用 LINE 登入，沒有可修改的密碼");
        }

        // setIfAbsent 當作冷卻鎖，避免被狂點「寄送驗證碼」把 Gmail 寄信額度耗光
        Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(
                RedisKeyConstants.passwordCodeCooldownKey(id), "1",
                Duration.ofSeconds(RedisKeyConstants.PASSWORD_CODE_COOLDOWN_SECONDS));
        if (!Boolean.TRUE.equals(acquired)) {
            throw new BusinessException("驗證碼寄送過於頻繁，請稍後再試");
        }

        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        stringRedisTemplate.opsForValue().set(RedisKeyConstants.passwordCodeKey(id), code,
                Duration.ofSeconds(RedisKeyConstants.PASSWORD_CODE_TTL_SECONDS));
        stringRedisTemplate.delete(RedisKeyConstants.passwordCodeFailKey(id));

        try {
            mailService.sendEmail(member.getEmail(), "【洗車預約系統】修改密碼驗證碼",
                    "您好 " + member.getUsername() + "，\n\n您的修改密碼驗證碼為：" + code
                            + "\n驗證碼 " + (RedisKeyConstants.PASSWORD_CODE_TTL_SECONDS / 60)
                            + " 分鐘內有效，請勿將驗證碼告訴任何人。\n\n若這不是您本人的操作，請忽略此信件。");
        } catch (MailException e) {
            // 寄信失敗就把剛產生的驗證碼與冷卻一併清掉，讓使用者可以馬上重試
            stringRedisTemplate.delete(RedisKeyConstants.passwordCodeKey(id));
            stringRedisTemplate.delete(RedisKeyConstants.passwordCodeCooldownKey(id));
            throw new BusinessException("驗證碼寄送失敗，請稍後再試");
        }
    }

    @Override
    public void changePassword(Long id, String oldPassword, String newPassword, String verificationCode) {
        Member member = getById(id);
        verifyPasswordChangeCode(id, verificationCode);
        if (!passwordEncoder.matches(oldPassword, member.getPassword())) {
            throw new BusinessException("原密碼不正確");
        }
        member.setPassword(passwordEncoder.encode(newPassword));
        memberRepository.save(member);
        // 驗證碼只能用一次
        stringRedisTemplate.delete(RedisKeyConstants.passwordCodeKey(id));
        stringRedisTemplate.delete(RedisKeyConstants.passwordCodeFailKey(id));
    }

    private void verifyPasswordChangeCode(Long id, String inputCode) {
        String codeKey = RedisKeyConstants.passwordCodeKey(id);
        String failKey = RedisKeyConstants.passwordCodeFailKey(id);

        String stored = stringRedisTemplate.opsForValue().get(codeKey);
        if (stored == null) {
            throw new BusinessException("驗證碼已過期或尚未取得，請重新寄送");
        }
        boolean matched = MessageDigest.isEqual(
                stored.getBytes(StandardCharsets.UTF_8), inputCode.getBytes(StandardCharsets.UTF_8));
        if (matched) {
            return;
        }

        // 6 位數只有一百萬種組合，必須限制錯誤次數，否則可被暴力枚舉
        Long fails = stringRedisTemplate.opsForValue().increment(failKey);
        if (fails != null && fails == 1L) {
            stringRedisTemplate.expire(failKey, Duration.ofSeconds(RedisKeyConstants.PASSWORD_CODE_TTL_SECONDS));
        }
        if (fails != null && fails >= RedisKeyConstants.PASSWORD_CODE_MAX_FAILS) {
            stringRedisTemplate.delete(codeKey);
            stringRedisTemplate.delete(failKey);
            throw new BusinessException("驗證碼錯誤次數過多，請重新寄送驗證碼");
        }
        throw new BusinessException("驗證碼錯誤");
    }

    @Override
    @Transactional(readOnly = true)
    public List<Member> findAll() {
        return memberRepository.findAll();
    }
}
