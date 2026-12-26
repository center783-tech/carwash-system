package com.carwash.repository;

import com.carwash.constant.ReservationStatus;
import com.carwash.entity.Reservation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    boolean existsByVehicleIdAndStatusIn(Long vehicleId, java.util.Collection<com.carwash.constant.ReservationStatus> statuses);

    /** 某車位區在指定日期內，與 [start, end) 時段重疊的未取消預約數 */
    @org.springframework.data.jpa.repository.Query("select count(r) from Reservation r "
            + "where r.zone.id = :zoneId and r.reservationDate = :date "
            + "and r.status <> com.carwash.constant.ReservationStatus.CANCELLED "
            + "and r.timeSlotStart < :end and r.timeSlotEnd > :start")
    long countOverlapping(@org.springframework.data.repository.query.Param("zoneId") Long zoneId,
                          @org.springframework.data.repository.query.Param("date") LocalDate date,
                          @org.springframework.data.repository.query.Param("start") LocalTime start,
                          @org.springframework.data.repository.query.Param("end") LocalTime end);

    /** 這些車位區在指定日期的所有未取消預約的佔用時間（條件要和 countOverlapping 一致） */
    @Query("select new com.carwash.repository.SeatUse(r.zone.id, r.timeSlotStart, r.timeSlotEnd) from Reservation r "
            + "where r.zone.id in :zoneIds and r.reservationDate = :date "
            + "and r.status <> com.carwash.constant.ReservationStatus.CANCELLED")
    List<SeatUse> findSeatUses(@Param("zoneIds") java.util.Collection<Long> zoneIds, @Param("date") LocalDate date);

    /** 同一台車在指定日期內，與 [start, end) 時段重疊的未取消預約數 */
    @org.springframework.data.jpa.repository.Query("select count(r) from Reservation r "
            + "where r.vehicle.id = :vehicleId and r.reservationDate = :date "
            + "and r.status <> com.carwash.constant.ReservationStatus.CANCELLED "
            + "and r.timeSlotStart < :end and r.timeSlotEnd > :start")
    long countVehicleOverlapping(@org.springframework.data.repository.query.Param("vehicleId") Long vehicleId,
                                 @org.springframework.data.repository.query.Param("date") LocalDate date,
                                 @org.springframework.data.repository.query.Param("start") LocalTime start,
                                 @org.springframework.data.repository.query.Param("end") LocalTime end);

    /** 某員工在指定日期內，與 [start, end) 時段重疊的未取消預約數；excludeId 用來排除預約本身（重新指派時） */
    @org.springframework.data.jpa.repository.Query("select count(r) from Reservation r "
            + "where r.employee.id = :employeeId and r.reservationDate = :date and r.id <> :excludeId "
            + "and r.status <> com.carwash.constant.ReservationStatus.CANCELLED "
            + "and r.timeSlotStart < :end and r.timeSlotEnd > :start")
    long countEmployeeOverlapping(@org.springframework.data.repository.query.Param("employeeId") Long employeeId,
                                  @org.springframework.data.repository.query.Param("date") LocalDate date,
                                  @org.springframework.data.repository.query.Param("start") LocalTime start,
                                  @org.springframework.data.repository.query.Param("end") LocalTime end,
                                  @org.springframework.data.repository.query.Param("excludeId") Long excludeId);

    /**
     * 現場開單用：某車位區在指定日期內，與 [start, end) 重疊、還會佔車位的預約數。
     * 已取消或已完成（車已開走）的不算。
     */
    @org.springframework.data.jpa.repository.Query("select count(r) from Reservation r "
            + "where r.zone.id = :zoneId and r.reservationDate = :date "
            + "and r.status <> com.carwash.constant.ReservationStatus.CANCELLED "
            + "and r.status <> com.carwash.constant.ReservationStatus.COMPLETED "
            + "and r.timeSlotStart < :end and r.timeSlotEnd > :start")
    long countActiveOverlapping(@org.springframework.data.repository.query.Param("zoneId") Long zoneId,
                                @org.springframework.data.repository.query.Param("date") LocalDate date,
                                @org.springframework.data.repository.query.Param("start") LocalTime start,
                                @org.springframework.data.repository.query.Param("end") LocalTime end);

    /** 現場開單用：某員工在指定日期內，與 [start, end) 重疊、還沒取消或完成的預約數 */
    @org.springframework.data.jpa.repository.Query("select count(r) from Reservation r "
            + "where r.employee.id = :employeeId and r.reservationDate = :date "
            + "and r.status <> com.carwash.constant.ReservationStatus.CANCELLED "
            + "and r.status <> com.carwash.constant.ReservationStatus.COMPLETED "
            + "and r.timeSlotStart < :end and r.timeSlotEnd > :start")
    long countEmployeeActiveOverlapping(@org.springframework.data.repository.query.Param("employeeId") Long employeeId,
                                        @org.springframework.data.repository.query.Param("date") LocalDate date,
                                        @org.springframework.data.repository.query.Param("start") LocalTime start,
                                        @org.springframework.data.repository.query.Param("end") LocalTime end);

    /** 會員已完成的預約，新的在前（現場查客人來店紀錄用） */
    List<Reservation> findByMemberIdAndStatusOrderByReservationDateDesc(Long memberId, ReservationStatus status);

    Page<Reservation> findByMemberId(Long memberId, Pageable pageable);

    Page<Reservation> findByMemberIdAndStatusIn(Long memberId, java.util.Collection<ReservationStatus> statuses, Pageable pageable);

    /**
     * 會員「我的預約」：等付款 → 已確認／服務中 → 已完成 → 已取消，跨頁也照這個順序。
     * 同組內離今天最近的在前：還沒到的由近到遠，之後才是日期已過的（新的在前）；已完成、已取消一律新的在前。
     * 排序寫在查詢裡，pageable 不要再帶 Sort。
     */
    @org.springframework.data.jpa.repository.Query(value = "select r from Reservation r "
            + "where r.member.id = :memberId and r.status in :statuses "
            + "order by case when r.status = com.carwash.constant.ReservationStatus.PENDING then 0 "
            + "when r.status in (com.carwash.constant.ReservationStatus.CONFIRMED, "
            + "com.carwash.constant.ReservationStatus.IN_PROGRESS) then 1 "
            + "when r.status = com.carwash.constant.ReservationStatus.COMPLETED then 2 else 3 end, "
            + "case when " + UPCOMING + " then 0 else 1 end, "
            + "case when " + UPCOMING + " then r.reservationDate end, "
            + "case when " + UPCOMING + " then r.timeSlotStart end, "
            + "r.reservationDate desc, r.timeSlotStart desc, r.id desc",
            countQuery = "select count(r) from Reservation r where r.member.id = :memberId and r.status in :statuses")
    Page<Reservation> findForMember(@org.springframework.data.repository.query.Param("memberId") Long memberId,
                                    @org.springframework.data.repository.query.Param("statuses") java.util.Collection<ReservationStatus> statuses,
                                    @org.springframework.data.repository.query.Param("today") LocalDate today,
                                    Pageable pageable);

    /** findForMember 用：還沒結束，而且日期是今天或之後 */
    String UPCOMING = "(r.status in (com.carwash.constant.ReservationStatus.PENDING, "
            + "com.carwash.constant.ReservationStatus.CONFIRMED, com.carwash.constant.ReservationStatus.IN_PROGRESS) "
            + "and r.reservationDate >= :today)";

    @Query("select r from Reservation r where r.reservationDate = :date and (:branchId is null or r.branchId = :branchId)")
    List<Reservation> findByDate(@Param("date") LocalDate date, @Param("branchId") Long branchId);

    /** 依日期範圍查詢（含頭尾兩天），給後台查詢用 */
    @Query("select r from Reservation r where r.reservationDate between :startDate and :endDate "
            + "and (:branchId is null or r.branchId = :branchId)")
    List<Reservation> findByDateRange(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate,
                                      @Param("branchId") Long branchId);

    /** 報表用：日期範圍（含頭尾）內的預約數 */
    @Query("select count(r) from Reservation r where r.reservationDate between :start and :end "
            + "and (:branchId is null or r.branchId = :branchId)")
    long countInRange(@Param("start") LocalDate start, @Param("end") LocalDate end, @Param("branchId") Long branchId);

    @Query("select count(r) from Reservation r where r.reservationDate between :start and :end and r.status = :status "
            + "and (:branchId is null or r.branchId = :branchId)")
    long countInRangeByStatus(@Param("start") LocalDate start, @Param("end") LocalDate end,
                              @Param("status") ReservationStatus status, @Param("branchId") Long branchId);

    /** 預約編號用：同分店、指定日期們的所有預約（含已取消）的 [id, 日期]，依 id 由小到大 */
    @Query("select r.id, r.reservationDate from Reservation r "
            + "where r.branchId = :branchId and r.reservationDate in :dates order by r.id")
    List<Object[]> findIdAndDateByBranchAndDates(@Param("branchId") Long branchId,
                                                 @Param("dates") java.util.Collection<LocalDate> dates);

    /** 報表明細用：日期範圍（含頭尾）內的全部預約，一併載入會員、車輛、員工、優惠券避免 N+1 */
    @Query("select r from Reservation r join fetch r.member join fetch r.vehicle "
            + "left join fetch r.employee left join fetch r.coupon "
            + "where r.reservationDate >= :from and r.reservationDate <= :to "
            + "and (:branchId is null or r.branchId = :branchId)")
    List<Reservation> findWithDetailsBetween(@Param("from") LocalDate from, @Param("to") LocalDate to,
                                             @Param("branchId") Long branchId);

    List<Reservation> findByEmployeeIdAndReservationDate(Long employeeId, LocalDate reservationDate);

    List<Reservation> findByStatus(ReservationStatus status);

    /** 建立時間早於 cutoff、仍待確認、有信用卡／LINE Pay 未付款單且沒有任何已付款單的預約（逾時未付款，供自動取消） */
    @org.springframework.data.jpa.repository.Query("select r from Reservation r "
            + "where r.status = com.carwash.constant.ReservationStatus.PENDING and r.createdAt < :cutoff "
            + "and exists (select 1 from Payment p where p.reservation = r "
            + "and p.paymentMethod in (com.carwash.constant.PaymentMethod.CREDIT_CARD, "
            + "com.carwash.constant.PaymentMethod.LINE_PAY) "
            + "and p.paymentStatus = com.carwash.constant.PaymentStatus.UNPAID) "
            + "and not exists (select 1 from Payment p2 where p2.reservation = r "
            + "and p2.paymentStatus = com.carwash.constant.PaymentStatus.PAID)")
    List<Reservation> findUnpaidCreditCardBefore(
            @org.springframework.data.repository.query.Param("cutoff") java.time.LocalDateTime cutoff);

    /** 檢查同一時段是否已被預約，用來做時段管理/避免重複預約 */
    boolean existsByEmployeeIdAndReservationDateAndTimeSlotStartAndStatusNot(
            Long employeeId,
            LocalDate reservationDate,
            LocalTime timeSlotStart,
            ReservationStatus excludedStatus
    );
}
