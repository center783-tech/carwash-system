package com.carwash.service;

import com.carwash.entity.Admin;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.AdminRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 後台帳號自己修改密碼。需要目前密碼；已啟用兩步驟驗證的帳號還要再輸入驗證碼（或備用碼），
 * 避免只靠被盜用的 token 就能改密碼。密碼錯誤與登入共用失敗次數，不能用這個端點暴力猜密碼。
 * 注意：JWT 是無狀態的，改密碼不會讓已發出的 token 立刻失效（最長 8 小時）。
 */
@Service
@RequiredArgsConstructor
@Transactional(noRollbackFor = BusinessException.class)
public class AdminPasswordService {

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;
    private final AdminTotpService totpService;
    private final TotpAuditLog audit;

    public void change(Long adminId, String currentPassword, String newPassword, String code, String ip) {
        Admin admin = adminRepository.findByIdForUpdate(adminId)
                .orElseThrow(() -> ResourceNotFoundException.of("帳號", adminId));
        loginAttemptService.checkNotLocked(LoginAttemptService.SCOPE_ADMIN, admin.getUsername());
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, admin.getPassword())) {
            loginAttemptService.recordFailure(LoginAttemptService.SCOPE_ADMIN, admin.getUsername());
            audit.record("PASSWORD_FAIL", admin.getId(), admin.getUsername(), ip);
            throw new BusinessException("目前密碼錯誤");
        }
        totpService.requireSecondFactorIfEnabled(admin, code, ip);
        if (passwordEncoder.matches(newPassword, admin.getPassword())) {
            throw new BusinessException("新密碼不可與目前密碼相同");
        }
        admin.setPassword(passwordEncoder.encode(newPassword));
        adminRepository.save(admin);
        audit.record("PASSWORD_CHANGED", admin.getId(), admin.getUsername(), ip);
    }
}
