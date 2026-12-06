package com.carwash.controller;

import com.carwash.controller.dto.PublicReviewResponse;
import com.carwash.controller.dto.PublicReviewSummaryResponse;
import com.carwash.controller.dto.ReviewRequest;
import com.carwash.controller.dto.ReviewResponse;
import com.carwash.response.ApiResponse;
import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import com.carwash.service.ReviewService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "評價", description = "已完成預約的評分與留言（每筆訂單一則）")
@RestController
@RequestMapping("/api/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final com.carwash.security.MemberAccess memberAccess;

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    private static final int MAX_PAGE_SIZE = 50;

    private final ReviewService reviewService;

    @PostMapping
    public ApiResponse<ReviewResponse> create(@Valid @RequestBody ReviewRequest req,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireSelf(req.getMemberId(), principal);
        ReviewResponse response = ReviewResponse.from(reviewService.create(
                req.getReservationId(), req.getMemberId(), req.getRating(), req.getComment(), req.getImageUrl()));
        return ApiResponse.success("評價成功", response);
    }

    @GetMapping("/member/{memberId}")
    public ApiResponse<Page<ReviewResponse>> listByMember(@PathVariable Long memberId,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "10") int size,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        memberAccess.requireSelfOrStaff(memberId, principal);
        Page<ReviewResponse> result = reviewService
                .listByMember(memberId, PageRequest.of(Math.max(page, 0), clampSize(size), NEWEST_FIRST))
                .map(ReviewResponse::from);
        return ApiResponse.success(result);
    }

    /** 公開評價列表，不用登入；會員帳號半隱藏 */
    @GetMapping("/public")
    public ApiResponse<Page<PublicReviewResponse>> listPublic(@RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "10") int size,
                                                              @RequestParam(required = false) Long branchId,
                                                              @AuthenticationPrincipal UserPrincipal principal) {
        Page<PublicReviewResponse> result = reviewService
                .listPublic(AccessGuard.publicBranch(principal, branchId), PageRequest.of(Math.max(page, 0), clampSize(size), NEWEST_FIRST))
                .map(PublicReviewResponse::from);
        return ApiResponse.success(result);
    }

    /** 公開評價的平均分數與各星等數量，不用登入 */
    @GetMapping("/public/summary")
    public ApiResponse<PublicReviewSummaryResponse> publicSummary(@RequestParam(required = false) Long branchId,
                                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(reviewService.publicSummary(AccessGuard.publicBranch(principal, branchId)));
    }

    private static int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }
}
