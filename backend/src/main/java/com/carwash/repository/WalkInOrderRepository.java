package com.carwash.repository;

import com.carwash.entity.WalkInOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface WalkInOrderRepository extends JpaRepository<WalkInOrder, Long> {

    @Query("select distinct o from WalkInOrder o left join fetch o.services left join fetch o.employee "
            + "left join fetch o.zone left join fetch o.member "
            + "where o.orderDate = :date and o.branchId = :branchId and o.deleted = false order by o.orderTime")
    List<WalkInOrder> findActiveByDate(@Param("branchId") Long branchId, @Param("date") LocalDate date);

    /** 日期落在 [from, to]（含兩端）、未刪除的現場訂單，新的在前（後台列表用） */
    @Query("select distinct o from WalkInOrder o left join fetch o.services left join fetch o.employee "
            + "where o.orderDate >= :from and o.orderDate <= :to and o.deleted = false "
            + "and (:branchId is null or o.branchId = :branchId) "
            + "order by o.orderDate desc, o.orderTime desc, o.id desc")
    List<WalkInOrder> findActiveBetween(@Param("from") LocalDate from, @Param("to") LocalDate to,
                                        @Param("branchId") Long branchId);

    Optional<WalkInOrder> findByIdAndDeletedFalse(Long id);

    Optional<WalkInOrder> findByClientRequestId(String clientRequestId);

    /**
     * 線上預約用：某停車區在指定日期、預估時段與 [start, end) 重疊、還沒完成的現場訂單數。
     * 現場單完成（車開走）就釋放車位。
     */
    @Query("select count(o) from WalkInOrder o where o.zone.id = :zoneId and o.orderDate = :date "
            + "and o.deleted = false and o.status <> com.carwash.constant.WalkInOrderStatus.COMPLETED "
            + "and o.orderTime < :end and o.estimatedEndTime > :start")
    long countActiveInZoneOverlapping(@Param("zoneId") Long zoneId,
                                      @Param("date") LocalDate date,
                                      @Param("start") LocalTime start,
                                      @Param("end") LocalTime end);

    /** 線上預約用：這些停車區在指定日期所有還沒完成的現場訂單的佔用時間（條件要和 countActiveInZoneOverlapping 一致） */
    @Query("select new com.carwash.repository.SeatUse(o.zone.id, o.orderTime, o.estimatedEndTime) from WalkInOrder o "
            + "where o.zone.id in :zoneIds and o.orderDate = :date "
            + "and o.deleted = false and o.status <> com.carwash.constant.WalkInOrderStatus.COMPLETED")
    List<SeatUse> findActiveSeatUses(@Param("zoneIds") java.util.Collection<Long> zoneIds, @Param("date") LocalDate date);

    /** 線上預約用：某員工在指定日期、預估時段與 [start, end) 重疊、還沒完成的現場訂單數 */
    @Query("select count(o) from WalkInOrder o where o.employee.id = :employeeId and o.orderDate = :date "
            + "and o.deleted = false and o.status <> com.carwash.constant.WalkInOrderStatus.COMPLETED "
            + "and o.orderTime < :end and o.estimatedEndTime > :start")
    long countEmployeeActiveOverlapping(@Param("employeeId") Long employeeId,
                                        @Param("date") LocalDate date,
                                        @Param("start") LocalTime start,
                                        @Param("end") LocalTime end);

    /**
     * 現場開單用：某停車區當天在 end 之前開始、還沒完成的現場訂單數。
     * 跟上面不同的是超過預估時間還沒按完成的單也算（車其實還在場內）；excludeId 沒有就傳 -1。
     */
    @Query("select count(o) from WalkInOrder o where o.zone.id = :zoneId and o.orderDate = :date "
            + "and o.deleted = false and o.status <> com.carwash.constant.WalkInOrderStatus.COMPLETED "
            + "and o.id <> :excludeId and o.orderTime < :end")
    long countOccupyingZone(@Param("zoneId") Long zoneId,
                            @Param("date") LocalDate date,
                            @Param("end") LocalTime end,
                            @Param("excludeId") Long excludeId);

    /** 現場開單用：某員工當天在 end 之前開始、還沒完成的現場訂單數；excludeId 沒有就傳 -1 */
    @Query("select count(o) from WalkInOrder o where o.employee.id = :employeeId and o.orderDate = :date "
            + "and o.deleted = false and o.status <> com.carwash.constant.WalkInOrderStatus.COMPLETED "
            + "and o.id <> :excludeId and o.orderTime < :end")
    long countEmployeeOccupying(@Param("employeeId") Long employeeId,
                                @Param("date") LocalDate date,
                                @Param("end") LocalTime end,
                                @Param("excludeId") Long excludeId);

    /** 同一車牌未刪除的現場訂單，新的在前（客人來店紀錄） */
    @Query("select distinct o from WalkInOrder o left join fetch o.services "
            + "where o.plateNumber = :plate and o.branchId = :branchId and o.deleted = false "
            + "order by o.orderDate desc, o.orderTime desc")
    List<WalkInOrder> findHistoryByPlate(@Param("branchId") Long branchId, @Param("plate") String plate);

    /** 已收款、未刪除、日期落在 [from, to) 的現場訂單（報表用） */
    @Query("select distinct o from WalkInOrder o left join fetch o.services "
            + "where o.deleted = false and o.paidAt is not null and o.orderDate >= :from and o.orderDate < :to "
            + "and (:branchId is null or o.branchId = :branchId)")
    List<WalkInOrder> findPaidBetween(@Param("from") LocalDate from, @Param("to") LocalDate to,
                                      @Param("branchId") Long branchId);
}
