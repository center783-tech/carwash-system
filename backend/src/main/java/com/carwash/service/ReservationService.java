package com.carwash.service;

import com.carwash.entity.Employee;
import com.carwash.entity.Reservation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

public interface ReservationService {

    /**
     * 建立預約：檢查時段是否衝突、計算金額（套用優惠券後的總額）。
     *
     * @param memberId   會員 id
     * @param vehicleId  車輛 id
     * @param serviceId  服務項目 id
     * @param employeeId 指定員工 id，可為 null（後續由後台指派）
     * @param zoneId     車位區 id，必填；該區在預約時段內必須還有空車位
     * @param couponId   欲使用的優惠券 id（member_coupons.id），可為 null
     */
    Reservation createReservation(Long memberId, Long vehicleId, java.util.List<Long> serviceIds, Long employeeId, Long zoneId,
                                   LocalDate reservationDate, java.time.LocalTime timeSlotStart,
                                   Long couponId, String remark);

    Reservation confirm(Long reservationId, Long employeeId);

    /**
     * 後台指派（或改派）預約的服務員工；employeeId 為 null 代表取消指派。
     * 員工必須在職、能做此服務項目、當天有排班且未請假、且時段不與他其他預約重疊。
     */
    Reservation assignEmployee(Long reservationId, Long employeeId);

    /** 這筆預約目前可指派的員工清單（已套用 assignEmployee 的全部條件） */
    List<Employee> listAssignableEmployees(Long reservationId);

    /**
     * 後台取消：不受會員自行取消期限的限制，並記錄操作人。
     * 有指定員工時，必須是該預約分店的在職員工，否則拒絕（不改狀態也不退款）。
     */
    Reservation cancel(Long reservationId, StoreCancelOperator operator);

    /** 會員自行取消：超過期限（見 SelfCancelPolicy）會被拒絕，不改狀態也不退款 */
    Reservation cancelByMember(Long reservationId);

    /** 這筆預約現在是否已超過會員自行取消的期限（以伺服器時間判斷） */
    boolean isSelfCancelClosed(Reservation reservation);

    /** 逾時自動取消用：只有仍待確認且沒有任何已付款單才取消，回傳是否真的取消（不會觸發退款） */
    boolean cancelIfStillUnpaid(Long reservationId);

    Reservation complete(Long reservationId);

    Reservation getById(Long id);

    Page<Reservation> listByMember(Long memberId, Pageable pageable);

    /** 只列出指定狀態的預約；statuses 為空代表不篩選 */
    Page<Reservation> listByMember(Long memberId, java.util.List<com.carwash.constant.ReservationStatus> statuses, Pageable pageable);

    /** 會員自己看的列表：等付款的跨頁排在最前面，同組內最近的在前；statuses 為空代表不篩選，pageable 的排序不採用 */
    Page<Reservation> listForMember(Long memberId, java.util.List<com.carwash.constant.ReservationStatus> statuses, Pageable pageable);

    /** branchId 為 null 查全部分店（只有總部會傳 null） */
    List<Reservation> listByDate(Long branchId, LocalDate date);

    /** 依日期範圍查詢（含頭尾兩天） */
    List<Reservation> listByDateRange(Long branchId, LocalDate startDate, LocalDate endDate);
}
