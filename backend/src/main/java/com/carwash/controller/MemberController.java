package com.carwash.controller;

import com.carwash.controller.dto.*;
import com.carwash.entity.Member;
import com.carwash.response.ApiResponse;
import com.carwash.security.AccessGuard;
import com.carwash.security.JwtTokenProvider;
import com.carwash.security.UserPrincipal;
import com.carwash.exception.BusinessException;
import com.carwash.service.AccountRecoveryService;
import com.carwash.service.LineLoginService;
import com.carwash.service.MemberService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@Tag(name = "會員", description = "會員註冊、登入、個資維護")
@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;
    private final AccountRecoveryService accountRecoveryService;
    private final LineLoginService lineLoginService;
    private final JwtTokenProvider jwtTokenProvider;

    @PostMapping("/register")
    public ApiResponse<MemberResponse> register(@Valid @RequestBody RegisterRequest req) {
        Member member = Member.builder()
                .username(req.getUsername())
                .password(req.getPassword())
                .email(req.getEmail())
                .phone(req.getPhone())
                .realName(req.getRealName())
                .build();
        // 從 LINE 登入轉來註冊的，註冊同時綁定 LINE
        Member saved = StringUtils.hasText(req.getLineTicket())
                ? lineLoginService.registerAndBind(member, req.getLineTicket())
                : memberService.register(member);
        return ApiResponse.success("註冊成功", MemberResponse.from(saved));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        Member member = memberService.login(req.getUsername(), req.getPassword());
        return ApiResponse.success(issueLogin(member));
    }

    // ------- LINE 登入（公開端點）-------
    @GetMapping("/line/authorize-url")
    public ApiResponse<String> lineAuthorizeUrl() {
        return ApiResponse.success(lineLoginService.buildAuthorizeUrl());
    }

    @PostMapping("/line/login")
    public ApiResponse<LineLoginResponse> lineLogin(@Valid @RequestBody LineLoginRequest req) {
        return ApiResponse.success(toLineLoginResponse(lineLoginService.login(req.getCode(), req.getState())));
    }

    /** 前端啟動時查詢 LIFF ID；未設定回傳 null，前端就不啟用 LIFF */
    @GetMapping("/line/liff-config")
    public ApiResponse<String> liffConfig() {
        return ApiResponse.success(lineLoginService.getLiffId());
    }

    @PostMapping("/line/liff-login")
    public ApiResponse<LineLoginResponse> liffLogin(@Valid @RequestBody LiffLoginRequest req) {
        return ApiResponse.success(toLineLoginResponse(lineLoginService.loginWithLiff(req.getIdToken())));
    }

    private LineLoginResponse toLineLoginResponse(LineLoginService.LineLoginResult result) {
        if (result.member() != null) {
            return LineLoginResponse.linked(issueLogin(result.member()));
        }
        return LineLoginResponse.unlinked(result.bindTicket(), result.displayName(), result.pictureUrl());
    }

    @PostMapping("/line/bind")
    public ApiResponse<LoginResponse> lineBind(@Valid @RequestBody LineBindRequest req) {
        Member member = lineLoginService.bindExisting(req.getTicket(), req.getUsername(), req.getPassword());
        return ApiResponse.success("LINE 綁定成功", issueLogin(member));
    }

    private LoginResponse issueLogin(Member member) {
        String token = jwtTokenProvider.generateToken(UserPrincipal.fromMember(member));
        return LoginResponse.of(token, member.getId(), member.getUsername(), "MEMBER");
    }

    // 以下四支為公開端點（SecurityConfig.PUBLIC_ENDPOINTS）。「寄信」一律回同樣訊息，不透露 Email 是否已註冊
    @PostMapping("/forgot-username")
    public ApiResponse<Void> forgotUsername(@Valid @RequestBody EmailRequest req) {
        accountRecoveryService.sendUsernameLink(req.getEmail());
        return ApiResponse.success("若此 Email 已註冊，查詢帳號的連結已寄出，請至信箱查收", null);
    }

    @PostMapping("/recover-username")
    public ApiResponse<String> recoverUsername(@Valid @RequestBody TokenRequest req) {
        return ApiResponse.success(accountRecoveryService.consumeUsernameToken(req.getToken()));
    }

    @PostMapping("/forgot-password")
    public ApiResponse<Void> forgotPassword(@Valid @RequestBody EmailRequest req) {
        accountRecoveryService.sendPasswordResetLink(req.getEmail());
        return ApiResponse.success("若此 Email 已註冊，重設密碼的連結已寄出，請至信箱查收", null);
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        accountRecoveryService.resetPassword(req.getToken(), req.getNewPassword());
        return ApiResponse.success("密碼已重設，請使用新密碼登入", null);
    }

    @GetMapping("/{id}")
    public ApiResponse<MemberResponse> getById(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireSelfOrStaff(id, principal);
        return ApiResponse.success(MemberResponse.from(memberService.getById(id)));
    }

    @PutMapping("/{id}")
    public ApiResponse<MemberResponse> updateProfile(@PathVariable Long id, @RequestBody UpdateProfileRequest req,
                                                   @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireSelf(id, principal);
        Member updates = Member.builder()
                .realName(req.getRealName())
                .phone(req.getPhone())
                .avatarUrl(req.getAvatarUrl())
                .build();
        return ApiResponse.success("更新成功", MemberResponse.from(memberService.updateProfile(id, updates)));
    }

    @PostMapping("/{id}/password/code")
    public ApiResponse<Void> sendPasswordChangeCode(@PathVariable Long id,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        requireSelf(id, principal);
        memberService.sendPasswordChangeCode(id);
        return ApiResponse.success("驗證碼已寄送至您的 Email", null);
    }

    @PutMapping("/{id}/password")
    public ApiResponse<Void> changePassword(@PathVariable Long id, @Valid @RequestBody ChangePasswordRequest req,
                                            @AuthenticationPrincipal UserPrincipal principal) {
        requireSelf(id, principal);
        memberService.changePassword(id, req.getOldPassword(), req.getNewPassword(), req.getVerificationCode());
        return ApiResponse.success("密碼修改成功", null);
    }

    /** 密碼相關操作只允許會員本人，避免登入後帶別人的 id 去改他人密碼 */
    private void requireSelf(Long id, UserPrincipal principal) {
        if (principal == null || !"MEMBER".equals(principal.getRole()) || !id.equals(principal.getId())) {
            throw new BusinessException("只能修改自己的密碼");
        }
    }
}
