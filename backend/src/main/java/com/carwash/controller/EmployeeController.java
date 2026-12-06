package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.controller.dto.AssignServicesRequest;
import com.carwash.controller.dto.EmployeePinRequest;
import com.carwash.controller.dto.EmployeeRequest;
import com.carwash.controller.dto.EmployeeResponse;
import com.carwash.controller.dto.EmployeeStatusRequest;
import com.carwash.entity.Employee;
import com.carwash.response.ApiResponse;
import com.carwash.service.EmployeeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@Tag(name = "員工", description = "後台員工資料與可服務項目指派")
@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;

    @PostMapping
    public ApiResponse<EmployeeResponse> create(@Valid @RequestBody EmployeeRequest req,
                                                @AuthenticationPrincipal UserPrincipal principal) {
        Employee employee = Employee.builder().name(req.getName()).phone(req.getPhone())
                .branchId(AccessGuard.writeBranch(principal, req.getBranchId()))
                .title(req.getTitle() == null || req.getTitle().isBlank() ? null : req.getTitle().trim()).build();
        return ApiResponse.success("新增員工成功", EmployeeResponse.from(employeeService.create(employee)));
    }

    @GetMapping
    public ApiResponse<List<EmployeeResponse>> list(@RequestParam(required = false) Long branchId,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(employeeService.findAll(AccessGuard.scopeBranch(principal, branchId)).stream()
                .map(EmployeeResponse::from).collect(Collectors.toList()));
    }

    @PutMapping("/{id}")
    public ApiResponse<EmployeeResponse> update(@PathVariable Long id, @Valid @RequestBody EmployeeRequest req,
                                                @AuthenticationPrincipal UserPrincipal principal) {
        guard(id, principal);
        return ApiResponse.success("員工資料已更新",
                EmployeeResponse.from(employeeService.update(id, req.getName(), req.getPhone(), req.getTitle())));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<EmployeeResponse> updateStatus(@PathVariable Long id,
                                                        @Valid @RequestBody EmployeeStatusRequest req,
                                                        @AuthenticationPrincipal UserPrincipal principal) {
        guard(id, principal);
        return ApiResponse.success(req.getStatus() == 1 ? "員工已啟用" : "員工已停用",
                EmployeeResponse.from(employeeService.updateStatus(id, req.getStatus())));
    }

    /** 設定或清除現場操作台 PIN 碼（僅 ADMIN，見 SecurityConfig） */
    @PutMapping("/{id}/pin")
    public ApiResponse<EmployeeResponse> updatePin(@PathVariable Long id, @Valid @RequestBody EmployeePinRequest req,
                                                   @AuthenticationPrincipal UserPrincipal principal) {
        guard(id, principal);
        boolean clear = req.getPin() == null || req.getPin().isBlank();
        return ApiResponse.success(clear ? "已清除 PIN 碼" : "PIN 碼已設定",
                EmployeeResponse.from(employeeService.updatePin(id, req.getPin())));
    }

    @GetMapping("/{id}")
    public ApiResponse<EmployeeResponse> getById(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        guard(id, principal);
        return ApiResponse.success(EmployeeResponse.from(employeeService.getById(id)));
    }

    @PutMapping("/{id}/services")
    public ApiResponse<EmployeeResponse> assignServices(@PathVariable Long id,
                                                          @Valid @RequestBody AssignServicesRequest req,
                                                          @AuthenticationPrincipal UserPrincipal principal) {
        guard(id, principal);
        Employee employee = employeeService.assignServices(id, req.getServiceIds());
        return ApiResponse.success("指派服務項目成功", EmployeeResponse.from(employee));
    }

    /** 只能操作自己分店的員工（總部不受限） */
    private void guard(Long employeeId, UserPrincipal principal) {
        AccessGuard.requireBranch(principal, employeeService.getById(employeeId).getBranchId());
    }

    @GetMapping("/available")
    public ApiResponse<List<EmployeeResponse>> findAvailable(@RequestParam(required = false) Long serviceId,
                                                             @RequestParam(required = false) List<Long> serviceIds) {
        List<Long> ids = serviceIds != null && !serviceIds.isEmpty() ? serviceIds
                : serviceId != null ? List.of(serviceId) : List.of();
        return ApiResponse.success(employeeService.findAvailableByServices(ids).stream()
                .map(EmployeeResponse::from).collect(Collectors.toList()));
    }
}
