package com.carwash.controller;

import com.carwash.controller.dto.StaffOrderRequests;
import com.carwash.controller.dto.StaffOrderResponse;
import com.carwash.response.ApiResponse;
import com.carwash.service.StaffOrderService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
    public ApiResponse<List<StaffOrderResponse>> today() {
        return ApiResponse.success(staffOrderService.listToday());
    }

    /** 歷史訂單：查指定日期 */
    @GetMapping
    public ApiResponse<List<StaffOrderResponse>> byDate(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success(staffOrderService.listByDate(date));
    }

    @PostMapping
    public ApiResponse<StaffOrderResponse> create(@Valid @RequestBody StaffOrderRequests.Create req) {
        return ApiResponse.success("建立訂單成功", staffOrderService.create(req));
    }

    @PatchMapping("/{id}")
    public ApiResponse<StaffOrderResponse> update(@PathVariable Long id,
                                                  @Valid @RequestBody StaffOrderRequests.Update req) {
        return ApiResponse.success("訂單已更新", staffOrderService.update(id, req));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<StaffOrderResponse> changeStatus(@PathVariable Long id,
                                                        @Valid @RequestBody StaffOrderRequests.ChangeStatus req) {
        return ApiResponse.success(staffOrderService.changeStatus(id, req));
    }

    @PostMapping("/{id}/payment")
    public ApiResponse<StaffOrderResponse> pay(@PathVariable Long id,
                                               @Valid @RequestBody StaffOrderRequests.Pay req) {
        return ApiResponse.success("收款成功", staffOrderService.pay(id, req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id, @Valid @RequestBody StaffOrderRequests.Delete req) {
        staffOrderService.delete(id, req.operatedByEmployeeId());
        return ApiResponse.success("訂單已刪除", null);
    }
}
