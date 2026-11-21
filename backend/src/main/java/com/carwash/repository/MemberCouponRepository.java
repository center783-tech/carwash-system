package com.carwash.repository;

import com.carwash.entity.MemberCoupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MemberCouponRepository extends JpaRepository<MemberCoupon, Long> {

    List<MemberCoupon> findByMemberId(Long memberId);

    List<MemberCoupon> findByMemberIdAndIsUsed(Long memberId, Integer isUsed);

    /** 現場使用已超過時限、還沒被轉成已使用的優惠券 */
    List<MemberCoupon> findByIsUsedAndRedeemStartedAtBefore(Integer isUsed, java.time.LocalDateTime cutoff);

    /**
     * 預約使用優惠券：只有「未使用、沒在現場出示中」才改成已使用，回傳更新筆數（0 = 已被用掉或正在出示）。
     * 用條件更新而不是先讀再寫，兩筆預約同時用同一張券時只有一筆會成功；version + 1 讓手上拿著舊資料的寫入失敗。
     */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE MemberCoupon mc SET mc.isUsed = 1, mc.usedAt = :now, mc.version = mc.version + 1 "
            + "WHERE mc.id = :id AND mc.isUsed = 0 AND mc.redeemStartedAt IS NULL")
    int markUsedIfAvailable(@Param("id") Long id, @Param("now") java.time.LocalDateTime now);
}
