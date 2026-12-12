package com.carwash.service;

import com.carwash.config.TotpProperties;
import com.carwash.constant.AdminRole;
import com.carwash.controller.dto.TotpDtos;
import com.carwash.entity.Admin;
import com.carwash.entity.AdminTotpBackupCode;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.AdminRepository;
import com.carwash.repository.AdminTotpBackupCodeRepository;
import com.carwash.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;

/**
 * 後台帳號的 TOTP 兩步驟驗證：登入第二步、設定、啟用、停用、備用碼、重置。
 *
 * 驗證失敗會累加錯誤次數並可能鎖定，這些變更必須在丟出 BusinessException 時仍然提交，
 * 所以整個類別設 noRollbackFor；需要比對的方法都先用悲觀鎖鎖住 admins 該列，避免同一組驗證碼被同時使用兩次。
 * 對外的錯誤訊息一律籠統，也不會把驗證碼、備用碼或密鑰寫進 log。
 */
@Service
@RequiredArgsConstructor
@Transactional(noRollbackFor = BusinessException.class)
public class AdminTotpService {

    static final String GENERIC_FAIL = "驗證碼錯誤或已過期";
    private static final String CHALLENGE_EXPIRED = "登入已逾時，請重新登入";
    /** 備用碼字元：去掉容易混淆的 0 O 1 I */
    private static final String BACKUP_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int BACKUP_CODE_LENGTH = 10;

    private final AdminRepository adminRepository;
    private final AdminTotpBackupCodeRepository backupCodeRepository;
    private final TotpCodeService totpCodeService;
    private final TotpCrypto totpCrypto;
    private final TotpProperties properties;
    private final TotpAuditLog audit;
    private final TotpRateLimiter rateLimiter;
    private final LoginAttemptService loginAttemptService;
    private final JwtTokenProvider jwtTokenProvider;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    // ---------------------------------------------------------------- 登入第二步

    /** 驗證 challengeToken 與驗證碼（或備用碼），成功回傳後台帳號，由呼叫端發正式 token */
    public Admin verifyLogin(String challengeToken, String code, String ip) {
        Long adminId = jwtTokenProvider.parseChallengeAdminId(challengeToken);
        if (adminId == null) {
            throw new BusinessException(CHALLENGE_EXPIRED);
        }
        rateLimiter.check(ip, adminId);
        Admin admin = adminRepository.findByIdForUpdate(adminId)
                .orElseThrow(() -> new BusinessException(CHALLENGE_EXPIRED));
        if (admin.getStatus() == null || admin.getStatus() == 0
                || !Boolean.TRUE.equals(admin.getTotpEnabled()) || admin.getTotpSecretEnc() == null) {
            throw new BusinessException(CHALLENGE_EXPIRED);
        }
        checkSecondFactor(admin, code, ip, true);
        audit.record("LOGIN_VERIFIED", admin.getId(), admin.getUsername(), ip);
        return admin;
    }

    // ---------------------------------------------------------------- 設定與啟用

    @Transactional(readOnly = true, noRollbackFor = BusinessException.class)
    public TotpDtos.StatusResponse status(Long adminId) {
        Admin admin = load(adminId);
        boolean enabled = Boolean.TRUE.equals(admin.getTotpEnabled());
        int remaining = enabled ? backupCodeRepository.findByAdminIdAndUsedAtIsNull(adminId).size() : 0;
        return new TotpDtos.StatusResponse(enabled, properties.isRequiredForAdmin() && admin.getRole() == AdminRole.ADMIN, remaining);
    }

    /** 產生新密鑰並暫存（尚未啟用），回傳 QR code 與純文字密鑰 */
    public TotpDtos.SetupResponse setup(Long adminId, String ip) {
        Admin admin = lock(adminId);
        if (Boolean.TRUE.equals(admin.getTotpEnabled())) {
            throw new BusinessException("已啟用兩步驟驗證，如需重新設定請先關閉");
        }
        String secret = totpCodeService.generateSecret();
        admin.setTotpSecretEnc(totpCrypto.encrypt(secret));
        admin.setTotpLastUsedStep(null);
        adminRepository.save(admin);
        audit.record("SETUP_STARTED", admin.getId(), admin.getUsername(), ip);
        String uri = totpCodeService.otpAuthUri(admin.getUsername(), secret);
        return new TotpDtos.SetupResponse(uri, totpCodeService.qrPngBase64(uri), secret);
    }

    /** 輸入驗證器上的第一組驗證碼確認無誤才正式啟用，並一次性回傳備用碼 */
    public List<String> enable(Long adminId, String code, String ip) {
        Admin admin = lock(adminId);
        if (Boolean.TRUE.equals(admin.getTotpEnabled())) {
            throw new BusinessException("已啟用兩步驟驗證");
        }
        if (admin.getTotpSecretEnc() == null) {
            throw new BusinessException("請先產生密鑰並掃描 QR code");
        }
        rateLimiter.check(ip, adminId);
        checkSecondFactor(admin, code, ip, false);
        admin.setTotpEnabled(true);
        admin.setTotpConfirmedAt(LocalDateTime.now(clock));
        adminRepository.save(admin);
        audit.record("ENABLED", admin.getId(), admin.getUsername(), ip);
        return issueBackupCodes(admin);
    }

    // ---------------------------------------------------------------- 停用、備用碼、重置

    public void disable(Long adminId, String password, String code, String ip) {
        Admin admin = lock(adminId);
        requireEnabled(admin);
        rateLimiter.check(ip, adminId);
        checkPassword(admin, password, ip);
        checkSecondFactor(admin, code, ip, true);
        clearTotp(admin);
        audit.record("DISABLED", admin.getId(), admin.getUsername(), ip);
    }

    /** 重新產生備用碼，舊的全部作廢 */
    public List<String> regenerateBackupCodes(Long adminId, String password, String code, String ip) {
        Admin admin = lock(adminId);
        requireEnabled(admin);
        rateLimiter.check(ip, adminId);
        checkPassword(admin, password, ip);
        checkSecondFactor(admin, code, ip, true);
        List<String> codes = issueBackupCodes(admin);
        audit.record("BACKUP_CODES_REGENERATED", admin.getId(), admin.getUsername(), ip);
        return codes;
    }

    /** 總部替「其他」帳號重置 2FA（手機遺失）；不能重置自己，避免 token 被盜用就能關掉 2FA */
    public void reset(Long targetId, Long operatorId, String operatorName, String ip) {
        if (targetId.equals(operatorId)) {
            throw new BusinessException("不能重置自己的兩步驟驗證");
        }
        Admin target = lock(targetId);
        clearTotp(target);
        audit.record("RESET", target.getId(), target.getUsername(), ip, "by=" + operatorName);
    }

    /**
     * 已啟用兩步驟驗證的帳號才檢查驗證碼（或備用碼）；沒啟用就直接放行。
     * 給「修改密碼」這類敏感操作用，呼叫端必須已用 findByIdForUpdate 鎖住這個帳號。
     */
    public void requireSecondFactorIfEnabled(Admin admin, String code, String ip) {
        if (!Boolean.TRUE.equals(admin.getTotpEnabled())) {
            return;
        }
        if (code == null || code.isBlank()) {
            throw new BusinessException("請輸入驗證碼");
        }
        rateLimiter.check(ip, admin.getId());
        checkSecondFactor(admin, code, ip, true);
    }

    // ---------------------------------------------------------------- 內部

    private Admin load(Long adminId) {
        return adminRepository.findById(adminId).orElseThrow(() -> ResourceNotFoundException.of("帳號", adminId));
    }

    private Admin lock(Long adminId) {
        return adminRepository.findByIdForUpdate(adminId).orElseThrow(() -> ResourceNotFoundException.of("帳號", adminId));
    }

    private void requireEnabled(Admin admin) {
        if (!Boolean.TRUE.equals(admin.getTotpEnabled())) {
            throw new BusinessException("尚未啟用兩步驟驗證");
        }
    }

    /** 密碼錯誤與登入共用失敗計數，避免用這些端點暴力猜密碼 */
    private void checkPassword(Admin admin, String rawPassword, String ip) {
        loginAttemptService.checkNotLocked(LoginAttemptService.SCOPE_ADMIN, admin.getUsername());
        if (rawPassword == null || !passwordEncoder.matches(rawPassword, admin.getPassword())) {
            loginAttemptService.recordFailure(LoginAttemptService.SCOPE_ADMIN, admin.getUsername());
            audit.record("PASSWORD_FAIL", admin.getId(), admin.getUsername(), ip);
            throw new BusinessException("密碼錯誤");
        }
    }

    /**
     * 檢查鎖定 → 驗證碼 → 更新錯誤次數。連續錯誤達上限就鎖定一段時間，鎖定期間連正確的驗證碼都不受理。
     * 呼叫端必須已用 lock() 鎖住這個帳號。
     */
    private void checkSecondFactor(Admin admin, String code, String ip, boolean allowBackupCode) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime lockedUntil = admin.getTotpLockedUntil();
        if (lockedUntil != null && lockedUntil.isAfter(now)) {
            audit.record("LOCKED_REJECT", admin.getId(), admin.getUsername(), ip);
            long minutes = Math.max(1, (Duration.between(now, lockedUntil).toSeconds() + 59) / 60);
            throw new BusinessException("驗證失敗次數過多，請 " + minutes + " 分鐘後再試");
        }
        if (!verifyCode(admin, code, ip, allowBackupCode, now)) {
            int fails = (admin.getTotpFailedAttempts() == null ? 0 : admin.getTotpFailedAttempts()) + 1;
            audit.record("VERIFY_FAIL", admin.getId(), admin.getUsername(), ip);
            if (fails >= properties.getMaxFailedAttempts()) {
                admin.setTotpLockedUntil(now.plusMinutes(properties.getLockMinutes()));
                fails = 0;
                audit.record("LOCKED", admin.getId(), admin.getUsername(), ip);
            }
            admin.setTotpFailedAttempts(fails);
            adminRepository.save(admin);
            throw new BusinessException(GENERIC_FAIL);
        }
        admin.setTotpFailedAttempts(0);
        admin.setTotpLockedUntil(null);
        adminRepository.save(admin);
    }

    private boolean verifyCode(Admin admin, String code, String ip, boolean allowBackupCode, LocalDateTime now) {
        String input = code == null ? "" : code.trim();
        if (input.matches("\\d{6}")) {
            String secret = totpCrypto.decrypt(admin.getTotpSecretEnc());
            OptionalLong step = totpCodeService.matchStep(secret, input);
            // 時間步必須比上一次成功的更新，同一組驗證碼在有效期內不能用第二次
            if (step.isPresent() && (admin.getTotpLastUsedStep() == null || step.getAsLong() > admin.getTotpLastUsedStep())) {
                admin.setTotpLastUsedStep(step.getAsLong());
                return true;
            }
            return false;
        }
        if (!allowBackupCode) {
            return false;
        }
        String backup = input.replace("-", "").replace(" ", "").toUpperCase(Locale.ROOT);
        if (backup.length() != BACKUP_CODE_LENGTH) {
            return false;
        }
        for (AdminTotpBackupCode stored : backupCodeRepository.findByAdminIdAndUsedAtIsNull(admin.getId())) {
            if (passwordEncoder.matches(backup, stored.getCodeHash())) {
                stored.setUsedAt(now);
                backupCodeRepository.save(stored);
                audit.record("BACKUP_CODE_USED", admin.getId(), admin.getUsername(), ip);
                return true;
            }
        }
        return false;
    }

    /** 作廢舊的、產生新的備用碼；回傳明文（只有這一次），資料庫只存 BCrypt 雜湊 */
    private List<String> issueBackupCodes(Admin admin) {
        backupCodeRepository.deleteByAdminId(admin.getId());
        backupCodeRepository.flush();
        List<String> plain = new ArrayList<>();
        for (int i = 0; i < properties.getBackupCodeCount(); i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < BACKUP_CODE_LENGTH; j++) {
                sb.append(BACKUP_ALPHABET.charAt(random.nextInt(BACKUP_ALPHABET.length())));
            }
            String raw = sb.toString();
            backupCodeRepository.save(AdminTotpBackupCode.builder()
                    .adminId(admin.getId())
                    .codeHash(passwordEncoder.encode(raw))
                    .build());
            plain.add(raw.substring(0, 5) + "-" + raw.substring(5));
        }
        return plain;
    }

    private void clearTotp(Admin admin) {
        admin.setTotpSecretEnc(null);
        admin.setTotpEnabled(false);
        admin.setTotpConfirmedAt(null);
        admin.setTotpFailedAttempts(0);
        admin.setTotpLockedUntil(null);
        admin.setTotpLastUsedStep(null);
        adminRepository.save(admin);
        backupCodeRepository.deleteByAdminId(admin.getId());
    }
}
