package com.carwash.service;

import com.carwash.controller.dto.PublicReviewSummaryResponse;
import com.carwash.entity.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.Set;

public interface ReviewService {

    Review create(Long reservationId, Long memberId, Integer rating, String comment, String imageUrl);

    Page<Review> listByMember(Long memberId, Pageable pageable);

    /** 所有人都看得到的評價列表 */
    Page<Review> listPublic(Long branchId, Pageable pageable);

    /** 公開評價的平均分數與各星等數量 */
    PublicReviewSummaryResponse publicSummary(Long branchId);

    /** 這些預約中已經評價過的預約 id */
    Set<Long> reviewedReservationIds(Collection<Long> reservationIds);
}
