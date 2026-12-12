package com.carwash.controller;

import com.carwash.constant.AdminRole;
import com.carwash.security.AccessGuard;
import org.springframework.security.access.AccessDeniedException;
import com.carwash.controller.dto.AccountResponse;
import com.carwash.controller.dto.CreateAccountRequest;
import com.carwash.controller.dto.EmployeeStatusRequest;
import com.carwash.response.ApiResponse;
import com.carwash.security.UserPrincipal;
import com.carwash.security.ClientIp;
import com.carwash.service.AdminService;
import com.carwash.service.AdminTotpService;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "後台帳號管理", description = "建立 / 停用後台帳號（僅限 ADMIN，見 SecurityConfig）")
@RestController
@RequestMapping("/api/admin/accounts")
@RequiredArgsConstructor
public class AdminAccountController {

    private final AdminService adminService;
    private final AdminTotpService adminTotpService;

    @GetMapping
    public ApiResponse<List<AccountResponse>> list(@RequestParam(required = false) Long branchId,
                                                   @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(adminService.listAccounts(AccessGuard.scopeBranch(principal, branchId)).stream().map(AccountResponse::from).toList());
    }

    @PostMapping
    public ApiResponse<AccountResponse> create(@Valid @RequestBody CreateAccountRequest req,
                                                 @AuthenticationPrincipal UserPrincipal principal) {
        Long branchId = req.getBranchId();
        if (!AccessGuard.isHeadquarters(principal)) {
            // 店長只能替自己的分店建立店員與一般員工，不能建立店長或總部帳號
            if (req.getRole() == AdminRole.ADMIN || req.getRole() == AdminRole.MANAGER) {
                throw new AccessDeniedException("店長只能建立店員與一般員工帳號");
            }
            branchId = principal.getBranchId();
        }
        return ApiResponse.success("帳號建立成功",
                AccountResponse.from(adminService.createAccount(req.getUsername(), req.getPassword(), req.getRole(), branchId)));
    }

    /** 手機遺失時由總部重置「其他」帳號的兩步驟驗證（不能重置自己，見 AdminTotpService.reset） */
    @PostMapping("/{id}/totp/reset")
    public ApiResponse<Void> resetTotp(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal,
                                       HttpServletRequest request) {
        adminTotpService.reset(id, principal.getId(), principal.getUsername(), ClientIp.resolve(request));
        return ApiResponse.success("已重置該帳號的兩步驟驗證", null);
    }

    @PutMapping("/{id}/status")
    public ApiResponse<AccountResponse> updateStatus(@PathVariable Long id,
                                                       @Valid @RequestBody EmployeeStatusRequest req,
                                                       @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(AccountResponse.from(adminService.updateStatus(id, req.getStatus(), principal.getId(),
                AccessGuard.scopeBranch(principal, null))));
    }
}
