package com.carwash.controller;

import com.carwash.controller.dto.LoginResponse;
import com.carwash.controller.dto.TotpDtos;
import com.carwash.entity.Admin;
import com.carwash.response.ApiResponse;
import com.carwash.security.ClientIp;
import com.carwash.security.JwtTokenProvider;
import com.carwash.security.UserPrincipal;
import com.carwash.service.AdminTotpService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "後台兩步驟驗證", description = "TOTP（Google Authenticator）：登入第二步、設定、啟用、停用、備用碼")
@RestController
@RequestMapping("/api/admin/totp")
@RequiredArgsConstructor
public class AdminTotpController {

    private final AdminTotpService totpService;
    private final JwtTokenProvider jwtTokenProvider;

    /** 登入第二步（公開端點，身分靠 challengeToken）；成功後回傳和一般登入相同格式的正式 token */
    @PostMapping("/verify")
    public ApiResponse<LoginResponse> verify(@Valid @RequestBody TotpDtos.VerifyRequest req, HttpServletRequest request) {
        Admin admin = totpService.verifyLogin(req.getChallengeToken(), req.getCode(), ClientIp.resolve(request));
        String token = jwtTokenProvider.generateToken(UserPrincipal.fromAdmin(admin));
        return ApiResponse.success(LoginResponse.of(token, admin.getId(), admin.getUsername(), admin.getRole().name(), admin.getBranchId()));
    }

    @GetMapping("/status")
    public ApiResponse<TotpDtos.StatusResponse> status(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(totpService.status(principal.getId()));
    }

    @PostMapping("/setup")
    public ApiResponse<TotpDtos.SetupResponse> setup(@AuthenticationPrincipal UserPrincipal principal, HttpServletRequest request) {
        return ApiResponse.success(totpService.setup(principal.getId(), ClientIp.resolve(request)));
    }

    @PostMapping("/enable")
    public ApiResponse<TotpDtos.BackupCodesResponse> enable(@Valid @RequestBody TotpDtos.CodeRequest req,
                                                            @AuthenticationPrincipal UserPrincipal principal,
                                                            HttpServletRequest request) {
        return ApiResponse.success("兩步驟驗證已啟用",
                new TotpDtos.BackupCodesResponse(totpService.enable(principal.getId(), req.getCode(), ClientIp.resolve(request))));
    }

    @PostMapping("/disable")
    public ApiResponse<Void> disable(@Valid @RequestBody TotpDtos.PasswordCodeRequest req,
                                     @AuthenticationPrincipal UserPrincipal principal,
                                     HttpServletRequest request) {
        totpService.disable(principal.getId(), req.getPassword(), req.getCode(), ClientIp.resolve(request));
        return ApiResponse.success("兩步驟驗證已關閉", null);
    }

    @PostMapping("/backup-codes/regenerate")
    public ApiResponse<TotpDtos.BackupCodesResponse> regenerate(@Valid @RequestBody TotpDtos.PasswordCodeRequest req,
                                                                @AuthenticationPrincipal UserPrincipal principal,
                                                                HttpServletRequest request) {
        return ApiResponse.success("備用碼已重新產生，舊的備用碼已作廢",
                new TotpDtos.BackupCodesResponse(totpService.regenerateBackupCodes(
                        principal.getId(), req.getPassword(), req.getCode(), ClientIp.resolve(request))));
    }
}
