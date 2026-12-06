package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.controller.dto.SlotAvailabilityResponse;
import com.carwash.controller.dto.ZoneAvailabilityResponse;
import com.carwash.controller.dto.ZoneRequest;
import com.carwash.controller.dto.ZoneResponse;
import com.carwash.response.ApiResponse;
import com.carwash.service.ParkingZoneService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Tag(name = "車位區", description = "後台管理車位區與車位數；會員預約時查詢各區剩餘車位")
@RestController
@RequiredArgsConstructor
public class ParkingZoneController {

    private final ParkingZoneService parkingZoneService;

    /** 會員預約：指定日期時段下，各啟用車位區的剩餘車位（登入即可） */
    @GetMapping("/api/zones/availability")
    public ApiResponse<List<ZoneAvailabilityResponse>> availability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime start,
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) List<Long> serviceIds,
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(parkingZoneService.availability(AccessGuard.publicBranch(principal, branchId), date, start,
                resolveIds(serviceId, serviceIds)));
    }

    /** 會員預約：指定日期下各時段的剩餘車位（所有啟用車位區加總），用來讓滿的時段直接不能選 */
    @GetMapping("/api/zones/slots")
    public ApiResponse<List<SlotAvailabilityResponse>> slots(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) List<Long> serviceIds,
            @RequestParam(required = false) Long branchId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(parkingZoneService.slotAvailability(AccessGuard.publicBranch(principal, branchId), date,
                resolveIds(serviceId, serviceIds)));
    }

    /** serviceIds（可多項）優先；舊版只帶 serviceId 也接受 */
    private static List<Long> resolveIds(Long serviceId, List<Long> serviceIds) {
        if (serviceIds != null && !serviceIds.isEmpty()) {
            return serviceIds;
        }
        if (serviceId != null) {
            return List.of(serviceId);
        }
        throw new com.carwash.exception.BusinessException("請選擇服務項目");
    }

    // 以下僅限後台（SecurityConfig 的 /api/admin/** 規則）

    @GetMapping("/api/admin/zones")
    public ApiResponse<List<ZoneResponse>> listAll(@RequestParam(required = false) Long branchId,
                                                   @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(parkingZoneService.listAll(AccessGuard.scopeBranch(principal, branchId)).stream().map(ZoneResponse::from).toList());
    }

    @PostMapping("/api/admin/zones")
    public ApiResponse<ZoneResponse> create(@Valid @RequestBody ZoneRequest req,
                                            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("車位區新增成功",
                ZoneResponse.from(parkingZoneService.create(AccessGuard.writeBranch(principal, req.getBranchId()), req.getName(), req.getCapacity(), req.getStatus())));
    }

    @PutMapping("/api/admin/zones/{id}")
    public ApiResponse<ZoneResponse> update(@PathVariable Long id, @Valid @RequestBody ZoneRequest req,
                                            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, parkingZoneService.getById(id).getBranchId());
        return ApiResponse.success("車位區更新成功",
                ZoneResponse.from(parkingZoneService.update(id, req.getName(), req.getCapacity(), req.getStatus())));
    }
}
