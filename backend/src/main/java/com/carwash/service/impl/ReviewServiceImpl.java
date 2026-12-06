package com.carwash.service.impl;

import com.carwash.constant.ReservationStatus;
import com.carwash.controller.dto.PublicReviewSummaryResponse;
import com.carwash.entity.Member;
import com.carwash.entity.Reservation;
import com.carwash.entity.Review;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.MemberRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.ReviewRepository;
import com.carwash.service.ProfanityFilter;
import com.carwash.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class ReviewServiceImpl implements ReviewService {

    private final ReviewRepository reviewRepository;
    private final ReservationRepository reservationRepository;
    private final MemberRepository memberRepository;
    private final ProfanityFilter profanityFilter;

    @Override
    public Review create(Long reservationId, Long memberId, Integer rating, String comment, String imageUrl) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> ResourceNotFoundException.of("Reservation", reservationId));
        // 每筆評價都綁定一筆訂單，只能評價自己的訂單
        if (reservation.getMember() == null || !reservation.getMember().getId().equals(memberId)) {
            throw new BusinessException("只能評價自己的預約");
        }
        if (reservation.getStatus() != ReservationStatus.COMPLETED) {
            throw new BusinessException("只有已完成的預約才能評價");
        }
        if (reviewRepository.findByReservationId(reservationId).isPresent()) {
            throw new BusinessException("此預約已經評價過了");
        }
        if (rating < 1 || rating > 5) {
            throw new BusinessException("評分須介於 1 到 5 之間");
        }
        List<String> badWords = profanityFilter.findAll(comment);
        if (!badWords.isEmpty()) {
            throw new BusinessException("留言含有不當字詞（" + String.join("、", badWords) + "），請修改後再送出");
        }

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> ResourceNotFoundException.of("Member", memberId));

        Review review = Review.builder()
                .reservation(reservation)
                .member(member)
                .rating(rating)
                .comment(comment)
                .imageUrl(imageUrl)
                .build();
        return reviewRepository.save(review);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Review> listByMember(Long memberId, Pageable pageable) {
        return reviewRepository.findByMemberId(memberId, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Review> listPublic(Long branchId, Pageable pageable) {
        return reviewRepository.findAllWithDetails(branchId, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public PublicReviewSummaryResponse publicSummary(Long branchId) {
        Map<Integer, Long> counts = new LinkedHashMap<>();
        for (int star = 5; star >= 1; star--) {
            counts.put(star, 0L);
        }
        long total = 0;
        long sum = 0;
        for (ReviewRepository.RatingCount rc : reviewRepository.countByRating(branchId)) {
            counts.put(rc.getRating(), rc.getCount());
            total += rc.getCount();
            sum += rc.getRating() * rc.getCount();
        }
        double average = total == 0 ? 0 : Math.round(sum * 10.0 / total) / 10.0;
        return new PublicReviewSummaryResponse(total, average, counts);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> reviewedReservationIds(Collection<Long> reservationIds) {
        if (reservationIds == null || reservationIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(reviewRepository.findReviewedReservationIds(reservationIds));
    }
}
