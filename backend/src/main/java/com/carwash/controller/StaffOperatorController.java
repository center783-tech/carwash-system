package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.response.ApiResponse;
import com.carwash.service.EmployeeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "現場操作台", description = "選擇操作人時驗證 PIN 碼（僅限 ADMIN / STAFF，見 SecurityConfig）")
@RestController
@RequestMapping("/api/staff/operators")
@RequiredArgsConstructor
public class StaffOperatorController {

    private final EmployeeService employeeService;

    public record VerifyPinRequest(String pin) {
    }

    @PostMapping("/{id}/verify-pin")
    public ApiResponse<Void> verifyPin(@PathVariable Long id, @RequestBody VerifyPinRequest req,
                                       @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, employeeService.getById(id).getBranchId());
        employeeService.verifyPin(id, req.pin());
        return ApiResponse.success("PIN 碼正確", null);
    }
}
