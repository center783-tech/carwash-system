package com.carwash.controller;

import com.carwash.config.TotpProperties;
import com.carwash.security.ClientIp;
import com.carwash.service.AdminPasswordService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.constant.AdminRole;
import com.carwash.controller.dto.ChangeAdminPasswordRequest;
import com.carwash.controller.dto.LoginRequest;
import com.carwash.controller.dto.LoginResponse;
import com.carwash.entity.Admin;
import com.carwash.response.ApiResponse;
import com.carwash.security.JwtTokenProvider;
import com.carwash.security.UserPrincipal;
import com.carwash.service.AdminService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "後台管理員", description = "後台管理員登入")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final JwtTokenProvider jwtTokenProvider;
    private final TotpProperties totpProperties;
    private final AdminPasswordService adminPasswordService;

    /** 後台帳號修改自己的密碼（需要目前密碼；已啟用兩步驟驗證的再加驗證碼） */
    @PostMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangeAdminPasswordRequest req,
                                            @AuthenticationPrincipal UserPrincipal principal,
                                            HttpServletRequest request) {
        adminPasswordService.change(principal.getId(), req.getCurrentPassword(), req.getNewPassword(),
                req.getCode(), ClientIp.resolve(request));
        return ApiResponse.success("密碼已更新", null);
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        Admin admin = adminService.login(req.getUsername(), req.getPassword());
        UserPrincipal principal = UserPrincipal.fromAdmin(admin);
        // 已啟用兩步驟驗證：帳密正確也不發正式 token，改發只能呼叫 /api/admin/totp/verify 的暫時 token
        if (principal.isTotpEnabled()) {
            String challenge = jwtTokenProvider.generateChallengeToken(principal, totpProperties.getChallengeTtlSeconds());
            return ApiResponse.success(LoginResponse.totpRequired(challenge, admin.getId(), admin.getUsername(),
                    admin.getRole().name(), admin.getBranchId()));
        }
        String token = jwtTokenProvider.generateToken(principal);
        LoginResponse response = LoginResponse.of(token, admin.getId(), admin.getUsername(), admin.getRole().name(), admin.getBranchId());
        // 政策要求總部 ADMIN 必須啟用，但這個帳號還沒設定：token 只能用來做設定（由 JwtAuthenticationFilter 限制）
        if (totpProperties.isRequiredForAdmin() && admin.getRole() == AdminRole.ADMIN) {
            response.withTotpSetupRequired();
        }
        return ApiResponse.success(response);
    }
}
