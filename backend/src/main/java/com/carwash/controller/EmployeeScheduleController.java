package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.service.EmployeeService;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.controller.dto.EmployeeScheduleBatchRequest;
import com.carwash.controller.dto.EmployeeScheduleRequest;
import com.carwash.controller.dto.EmployeeScheduleResponse;
import com.carwash.entity.EmployeeSchedule;
import com.carwash.response.ApiResponse;
import com.carwash.service.EmployeeScheduleService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Tag(name = "員工排班", description = "員工排班建立、查詢、請假")
@RestController
@RequestMapping("/api/employees/{employeeId}/schedules")
@RequiredArgsConstructor
public class EmployeeScheduleController {

    private final EmployeeScheduleService scheduleService;
    private final EmployeeService employeeService;

    /** 只能操作自己分店員工的班表（總部不受限） */
    private void guardEmployee(Long employeeId, UserPrincipal principal) {
        AccessGuard.requireBranch(principal, employeeService.getById(employeeId).getBranchId());
    }

    /** 班表必須真的屬於路徑上的員工，且員工在自己的分店，避免帶別人的班表 id */
    private void guardSchedule(Long employeeId, Long scheduleId, UserPrincipal principal) {
        guardEmployee(employeeId, principal);
        if (!scheduleService.getById(scheduleId).getEmployee().getId().equals(employeeId)) {
            throw ResourceNotFoundException.of("EmployeeSchedule", scheduleId);
        }
    }

    @PostMapping
    public ApiResponse<EmployeeScheduleResponse> create(@PathVariable Long employeeId,
                                                          @Valid @RequestBody EmployeeScheduleRequest req,
                                                          @AuthenticationPrincipal UserPrincipal principal) {
        guardEmployee(employeeId, principal);
        EmployeeSchedule schedule = EmployeeSchedule.builder()
                .workDate(req.getWorkDate())
                .startTime(req.getStartTime())
                .endTime(req.getEndTime())
                .build();
        EmployeeSchedule saved = scheduleService.create(employeeId, schedule);
        return ApiResponse.success("新增排班成功", EmployeeScheduleResponse.from(saved));
    }

    @GetMapping
    public ApiResponse<List<EmployeeScheduleResponse>> list(@PathVariable Long employeeId,
                                                            @AuthenticationPrincipal UserPrincipal principal) {
        guardEmployee(employeeId, principal);
        return ApiResponse.success(scheduleService.listByEmployee(employeeId).stream()
                .map(EmployeeScheduleResponse::from).collect(Collectors.toList()));
    }

    @GetMapping("/by-date")
    public ApiResponse<List<EmployeeScheduleResponse>> listByDate(
            @PathVariable Long employeeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal UserPrincipal principal) {
        guardEmployee(employeeId, principal);
        return ApiResponse.success(scheduleService.listByEmployeeAndDate(employeeId, date).stream()
                .map(EmployeeScheduleResponse::from).collect(Collectors.toList()));
    }

    /** 一次排多天 */
    @PostMapping("/batch")
    public ApiResponse<List<EmployeeScheduleResponse>> createBatch(@PathVariable Long employeeId,
                                                                    @Valid @RequestBody EmployeeScheduleBatchRequest req,
                                                                    @AuthenticationPrincipal UserPrincipal principal) {
        guardEmployee(employeeId, principal);
        List<EmployeeScheduleResponse> created = scheduleService
                .createBatch(employeeId, req.getWorkDates(), req.getStartTime(), req.getEndTime()).stream()
                .map(EmployeeScheduleResponse::from).collect(Collectors.toList());
        return ApiResponse.success("已新增 " + created.size() + " 筆排班", created);
    }

    @PutMapping("/{scheduleId}/leave/cancel")
    public ApiResponse<Void> cancelLeave(@PathVariable Long employeeId, @PathVariable Long scheduleId,
                                         @AuthenticationPrincipal UserPrincipal principal) {
        guardSchedule(employeeId, scheduleId, principal);
        scheduleService.cancelLeave(scheduleId);
        return ApiResponse.success("已取消請假", null);
    }

    @DeleteMapping("/{scheduleId}")
    public ApiResponse<Void> delete(@PathVariable Long employeeId, @PathVariable Long scheduleId,
                                    @AuthenticationPrincipal UserPrincipal principal) {
        guardSchedule(employeeId, scheduleId, principal);
        scheduleService.delete(scheduleId);
        return ApiResponse.success("排班已刪除", null);
    }

    @PutMapping("/{scheduleId}/leave")
    public ApiResponse<Void> markLeave(@PathVariable Long employeeId, @PathVariable Long scheduleId,
                                       @AuthenticationPrincipal UserPrincipal principal) {
        guardSchedule(employeeId, scheduleId, principal);
        scheduleService.markLeave(scheduleId);
        return ApiResponse.success("已標記請假", null);
    }
}
