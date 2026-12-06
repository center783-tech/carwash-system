package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.controller.dto.WalkInOrderAdminResponse;
import com.carwash.response.ApiResponse;
import com.carwash.service.StaffOrderService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "後台現場訂單", description = "現場訂單列表（唯讀，ADMIN / STAFF，由 /api/admin/** 規則控管）")
@RestController
@RequestMapping("/api/admin/walk-in-orders")
@RequiredArgsConstructor
public class AdminWalkInOrderController {

    private final StaffOrderService staffOrderService;

    /** 不帶日期時查今天 */
    @GetMapping
    public ApiResponse<List<WalkInOrderAdminResponse>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal principal) {
        LocalDate start = startDate != null ? startDate : LocalDate.now();
        LocalDate end = endDate != null ? endDate : start;
        return ApiResponse.success(staffOrderService.listBetween(AccessGuard.scopeBranch(principal, branchId), start, end));
    }
}
