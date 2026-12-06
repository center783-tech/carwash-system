package com.carwash.controller;

import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.controller.dto.SessionOverrideBatchRequest;
import com.carwash.entity.SessionOverride;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.SessionOverrideRepository;
import com.carwash.response.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

@Tag(name = "班別設定", description = "後台設定某天的上午班/下午班休息或晚班加開；會員預約時依此開放時段")
@RestController
@RequiredArgsConstructor
public class SessionOverrideController {

    private final SessionOverrideRepository sessionOverrideRepository;

    /** 會員預約：今天起和預設不同的班別設定（登入即可） */
    @GetMapping("/api/session-overrides")
    public ApiResponse<List<SessionOverride>> upcoming(@RequestParam(required = false) Long branchId,
                                                       @AuthenticationPrincipal UserPrincipal principal) {
        Long branch = AccessGuard.viewBranch(principal, branchId);
        return ApiResponse.success(branch == null
                ? sessionOverrideRepository.findByOverrideDateGreaterThanEqualOrderByOverrideDateAscPeriodAsc(LocalDate.now())
                : sessionOverrideRepository.findByBranchIdAndOverrideDateGreaterThanEqualOrderByOverrideDateAscPeriodAsc(branch, LocalDate.now()));
    }

    // 以下僅限後台（SecurityConfig 的 /api/admin/** 規則）

    @GetMapping("/api/admin/session-overrides")
    public ApiResponse<List<SessionOverride>> listUpcoming(@RequestParam(required = false) Long branchId,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        return upcoming(branchId, principal);
    }

    /**
     * 一次設定多天的同一個班別。設定的結果和預設一樣（例如把原本就營業的上午班設為營業）時，
     * 代表「恢復預設」，會把既有的設定刪掉而不是多存一筆。
     */
    @PostMapping("/api/admin/session-overrides/batch")
    @Transactional
    public ApiResponse<List<SessionOverride>> saveBatch(@Valid @RequestBody SessionOverrideBatchRequest req,
                                                        @AuthenticationPrincipal UserPrincipal principal) {
        Long branchId = AccessGuard.writeBranch(principal, req.getBranchId());
        boolean backToDefault = req.getOpen() == req.getPeriod().defaultOpen();
        List<SessionOverride> saved = req.getDates().stream().distinct().map(d -> {
            var existing = sessionOverrideRepository.findByBranchIdAndOverrideDateAndPeriod(branchId, d, req.getPeriod());
            if (backToDefault) {
                existing.ifPresent(sessionOverrideRepository::delete);
                return null;
            }
            SessionOverride o = existing.orElseGet(() ->
                    SessionOverride.builder().branchId(branchId).overrideDate(d).period(req.getPeriod()).build());
            o.setOpen(req.getOpen());
            return sessionOverrideRepository.save(o);
        }).filter(Objects::nonNull).toList();
        return ApiResponse.success("班別設定完成", saved);
    }

    @DeleteMapping("/api/admin/session-overrides/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        SessionOverride override = sessionOverrideRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("SessionOverride", id));
        AccessGuard.requireBranch(principal, override.getBranchId());
        sessionOverrideRepository.delete(override);
        return ApiResponse.success("已恢復預設", null);
    }
}
