package com.carwash.controller;

import com.carwash.controller.dto.*;
import com.carwash.entity.Branch;
import com.carwash.entity.Member;
import com.carwash.response.ApiResponse;
import com.carwash.security.AccessGuard;
import com.carwash.security.JwtTokenProvider;
import com.carwash.security.UserPrincipal;
import com.carwash.exception.BusinessException;
import com.carwash.service.AccountRecoveryService;
import com.carwash.service.GoogleLoginService;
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

    private final com.carwash.security.MemberAccess memberAccess;

    private final MemberService memberService;
    private final AccountRecoveryService accountRecoveryService;
    private final LineLoginService lineLoginService;
    private final GoogleLoginService googleLoginService;
    private final JwtTokenProvider jwtTokenProvider;

    @PostMapping("/register")
    public ApiResponse<MemberResponse> register(@Valid @RequestBody RegisterRequest req) {
        Member member = Member.builder()
                .username(req.getUsername())
                .password(req.getPassword())
                .email(req.getEmail())
                .phone(req.getPhone())
                .realName(req.getRealName())
                .branchId(req.getBranchId() == null ? Branch.DEFAULT_ID : req.getBranchId())
                .build();
        return ApiResponse.success("註冊成功", MemberResponse.from(memberService.register(member)));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        Member member = memberService.login(req.getBranchId(), req.getUsername(), req.getPassword());
        return ApiResponse.success(issueLogin(member));
    }

    // ------- LINE 登入（公開端點）-------
    @GetMapping("/line/authorize-url")
    public ApiResponse<String> lineAuthorizeUrl(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(lineLoginService.buildAuthorizeUrl(branchId));
    }

    @PostMapping("/line/login")
    public ApiResponse<LoginResponse> lineLogin(@Valid @RequestBody OAuthLoginRequest req) {
        return ApiResponse.success(issueSocialLogin(lineLoginService.login(req.getCode(), req.getState())));
    }

    /** 前端啟動時查詢 LIFF ID；未設定回傳 null，前端就不啟用 LIFF */
    @GetMapping("/line/liff-config")
    public ApiResponse<String> liffConfig() {
        return ApiResponse.success(lineLoginService.getLiffId());
    }

    @PostMapping("/line/liff-login")
    public ApiResponse<LoginResponse> liffLogin(@Valid @RequestBody LiffLoginRequest req) {
        return ApiResponse.success(issueSocialLogin(lineLoginService.loginWithLiff(req.getIdToken(), req.getBranchId())));
    }

    // ------- Google 登入（公開端點）-------
    @GetMapping("/google/authorize-url")
    public ApiResponse<String> googleAuthorizeUrl(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(googleLoginService.buildAuthorizeUrl(branchId));
    }

    @PostMapping("/google/login")
    public ApiResponse<LoginResponse> googleLogin(@Valid @RequestBody OAuthLoginRequest req) {
        return ApiResponse.success(issueSocialLogin(googleLoginService.login(req.getCode(), req.getState())));
    }

    /** LINE / Google 自動建立的帳號是 line_xxx / google_xxx，畫面上改顯示姓名比較好認 */
    private LoginResponse issueSocialLogin(Member member) {
        String token = jwtTokenProvider.generateToken(UserPrincipal.fromMember(member));
        String displayName = StringUtils.hasText(member.getRealName()) ? member.getRealName() : member.getUsername();
        return LoginResponse.of(token, member.getId(), displayName, "MEMBER", member.getBranchId());
    }

    private LoginResponse issueLogin(Member member) {
        String token = jwtTokenProvider.generateToken(UserPrincipal.fromMember(member));
        return LoginResponse.of(token, member.getId(), member.getUsername(), "MEMBER", member.getBranchId());
    }

    // 以下四支為公開端點（SecurityConfig.PUBLIC_ENDPOINTS）。「寄信」一律回同樣訊息，不透露 Email 是否已註冊
    @PostMapping("/forgot-username")
    public ApiResponse<Void> forgotUsername(@Valid @RequestBody EmailRequest req) {
        accountRecoveryService.sendUsernameLink(req.getBranchId(), req.getEmail());
        return ApiResponse.success("若此 Email 已註冊，查詢帳號的連結已寄出，請至信箱查收", null);
    }

    @PostMapping("/recover-username")
    public ApiResponse<String> recoverUsername(@Valid @RequestBody TokenRequest req) {
        return ApiResponse.success(accountRecoveryService.consumeUsernameToken(req.getToken()));
    }

    @PostMapping("/forgot-password")
    public ApiResponse<Void> forgotPassword(@Valid @RequestBody EmailRequest req) {
        accountRecoveryService.sendPasswordResetLink(req.getBranchId(), req.getEmail());
        return ApiResponse.success("若此 Email 已註冊，重設密碼的連結已寄出，請至信箱查收", null);
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        accountRecoveryService.resetPassword(req.getToken(), req.getNewPassword());
        return ApiResponse.success("密碼已重設，請使用新密碼登入", null);
    }

    @GetMapping("/{id}")
    public ApiResponse<MemberResponse> getById(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        memberAccess.requireSelfOrStaff(id, principal);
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
