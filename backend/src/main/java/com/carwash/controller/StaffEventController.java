package com.carwash.controller;

import org.springframework.web.bind.annotation.RequestParam;
import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.carwash.realtime.StaffEventBroadcaster;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "現場操作台", description = "即時推播（SSE）：預約／付款／現場單有變動時通知平板重新載入（僅限 ADMIN / STAFF）")
@RestController
@RequestMapping("/api/staff/events")
@RequiredArgsConstructor
public class StaffEventController {

    private final StaffEventBroadcaster broadcaster;

    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe(HttpServletResponse response,
                                @RequestParam(required = false) Long branchId,
                                @AuthenticationPrincipal UserPrincipal principal) {
        // 告訴 Nginx 不要緩衝這個回應，事件才會即時送到平板
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
        return broadcaster.subscribe(AccessGuard.staffBranch(principal, branchId));
    }
}
