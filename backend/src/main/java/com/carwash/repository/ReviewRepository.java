package com.carwash.repository;

import com.carwash.entity.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    Optional<Review> findByReservationId(Long reservationId);

    @EntityGraph(attributePaths = {"member", "reservation", "reservation.serviceItem", "reservation.vehicle"})
    Page<Review> findByMemberId(Long memberId, Pageable pageable);

    /** 公開評價列表：會員、預約、主要服務一起撈，避免每筆各查一次 */
    @EntityGraph(attributePaths = {"member", "reservation", "reservation.serviceItem"})
    @Query("SELECT r FROM Review r WHERE r.member.branchId = :branchId")
    Page<Review> findAllWithDetails(@Param("branchId") Long branchId, Pageable pageable);

    /** 這些預約中已經評價過的預約 id（「我的預約」列表批次判斷用） */
    @Query("SELECT r.reservation.id FROM Review r WHERE r.reservation.id IN :reservationIds")
    List<Long> findReviewedReservationIds(@Param("reservationIds") Collection<Long> reservationIds);

    /** 各星等的評價數 */
    @Query("SELECT r.rating AS rating, COUNT(r) AS count FROM Review r WHERE r.member.branchId = :branchId GROUP BY r.rating")
    List<RatingCount> countByRating(@Param("branchId") Long branchId);

    interface RatingCount {
        Integer getRating();

        Long getCount();
    }
}
