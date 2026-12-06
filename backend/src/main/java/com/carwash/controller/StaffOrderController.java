package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.controller.dto.StaffAvailabilityResponse;
import com.carwash.controller.dto.StaffOrderRequests;
import com.carwash.controller.dto.StaffOrderResponse;
import com.carwash.response.ApiResponse;
import com.carwash.service.StaffOrderService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "現場操作台", description = "現場訂單（僅限 ADMIN / STAFF，見 SecurityConfig）；現場只收現金")
@RestController
@RequestMapping("/api/staff/orders")
@RequiredArgsConstructor
public class StaffOrderController {

    private final StaffOrderService staffOrderService;

    @GetMapping("/today")
    public ApiResponse<List<StaffOrderResponse>> today(@RequestParam(required = false) Long branchId,
                                                       @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(staffOrderService.listToday(AccessGuard.staffBranch(principal, branchId)));
    }

    /** 歷史訂單：查指定日期 */
    @GetMapping
    public ApiResponse<List<StaffOrderResponse>> byDate(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(staffOrderService.listByDate(AccessGuard.staffBranch(principal, branchId), date));
    }

    /** 開單前查詢：從現在開始做這些服務，各停車區剩幾個車位、哪些員工正在忙 */
    @GetMapping("/availability")
    public ApiResponse<StaffAvailabilityResponse> availability(
            @RequestParam(required = false) List<Long> serviceIds,
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(staffOrderService.availability(AccessGuard.staffBranch(principal, branchId), serviceIds));
    }

    /** 車位已滿或員工正在忙時回 409，確認後帶 force=true 重送；同一個 clientRequestId 只會建立一次 */
    @PostMapping
    public ApiResponse<StaffOrderResponse> create(@Valid @RequestBody StaffOrderRequests.Create req,
                                                  @RequestParam(required = false) Long branchId,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        try {
            return ApiResponse.success("建立訂單成功",
                    staffOrderService.create(AccessGuard.staffBranch(principal, branchId), req));
        } catch (DataIntegrityViolationException e) {
            // 同一個 clientRequestId 的兩個請求同時到：另一個已經建好，UNIQUE 擋下這個；回傳已建立的那張
            // （要在 service 的交易外查，原本的交易已經回滾）
            return staffOrderService.findByClientRequestId(req.clientRequestId())
                    .map(order -> ApiResponse.success("建立訂單成功", order))
                    .orElseThrow(() -> e);
        }
    }

    @PatchMapping("/{id}")
    public ApiResponse<StaffOrderResponse> update(@PathVariable Long id,
                                                  @Valid @RequestBody StaffOrderRequests.Update req,
                                                  @RequestParam(required = false) Long branchId,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("訂單已更新",
                staffOrderService.update(AccessGuard.staffBranch(principal, branchId), id, req));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<StaffOrderResponse> changeStatus(@PathVariable Long id,
                                                        @Valid @RequestBody StaffOrderRequests.ChangeStatus req,
                                                        @RequestParam(required = false) Long branchId,
                                                        @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(staffOrderService.changeStatus(AccessGuard.staffBranch(principal, branchId), id, req));
    }

    @PostMapping("/{id}/payment")
    public ApiResponse<StaffOrderResponse> pay(@PathVariable Long id,
                                               @Valid @RequestBody StaffOrderRequests.Pay req,
                                               @RequestParam(required = false) Long branchId,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("收款成功", staffOrderService.pay(AccessGuard.staffBranch(principal, branchId), id, req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id, @Valid @RequestBody StaffOrderRequests.Delete req,
                                    @RequestParam(required = false) Long branchId,
                                    @AuthenticationPrincipal UserPrincipal principal) {
        staffOrderService.delete(AccessGuard.staffBranch(principal, branchId), id, req.operatedByEmployeeId());
        return ApiResponse.success("訂單已刪除", null);
    }
}
