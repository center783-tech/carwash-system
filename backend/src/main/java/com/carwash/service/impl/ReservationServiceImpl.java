package com.carwash.service.impl;

import com.carwash.constant.BusinessHours;
import com.carwash.constant.CancelReason;
import com.carwash.constant.DiscountType;
import com.carwash.constant.PaymentProviders;
import com.carwash.constant.PaymentStatus;
import com.carwash.constant.ReservationStatus;
import com.carwash.constant.SelfCancelPolicy;
import com.carwash.entity.*;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.*;
import com.carwash.service.LinePayService;
import com.carwash.service.NewebPayService;
import com.carwash.service.PaymentLock;
import com.carwash.service.ReservationMailNotifier;
import com.carwash.service.ReservationService;
import com.carwash.service.StoreCancelOperator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class ReservationServiceImpl implements ReservationService {

    private final ReservationRepository reservationRepository;
    private final MemberRepository memberRepository;
    private final VehicleRepository vehicleRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeScheduleRepository employeeScheduleRepository;
    private final MemberCouponRepository memberCouponRepository;
    private final ParkingZoneRepository parkingZoneRepository;
    private final ClosedDateRepository closedDateRepository;
    private final com.carwash.repository.BranchRepository branchRepository;
    private final SessionOverrideRepository sessionOverrideRepository;
    private final NewebPayService newebPayService;
    private final LinePayService linePayService;
    private final WalkInOrderRepository walkInOrderRepository;
    private final ReservationMailNotifier mailNotifier;
    private final PaymentLock paymentLock;
    private final Clock clock;

    @Override
    public Reservation createReservation(Long memberId, Long vehicleId, List<Long> serviceIds, Long employeeId, Long zoneId,
                                          LocalDate reservationDate, LocalTime timeSlotStart,
                                          Long couponId, String remark) {

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> ResourceNotFoundException.of("Member", memberId));
        // LINE／Google 登入建立的會員沒有手機：預約前一定要補，店家才聯絡得到（前端會先跳視窗請他填）
        if (member.getPhone() == null || member.getPhone().isBlank()) {
            throw new BusinessException("請先填寫聯絡手機再預約");
        }
        // 鎖住這台車：同一台車同時送出兩筆預約（連點、多開分頁、不同車位區）時排隊檢查，不會兩筆都通過
        // 上鎖順序固定為 車輛 → 員工 → 車位區，避免互相等待造成死結
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(vehicleId)
                .orElseThrow(() -> ResourceNotFoundException.of("Vehicle", vehicleId));
        if (vehicle.getMember() == null || !vehicle.getMember().getId().equals(memberId)) {
            throw new BusinessException("這台車不屬於此會員");
        }
        if (serviceIds == null || serviceIds.isEmpty()) {
            throw new BusinessException("請選擇服務項目");
        }
        // 依選取順序去重：第一個是主要服務（使用者按「立即預約」的那一項）
        Long branchId = member.getBranchId();
        List<ServiceItem> services = serviceIds.stream().distinct()
                .map(id -> serviceItemRepository.findById(id)
                        .filter(s -> branchId.equals(s.getBranchId()))
                        .orElseThrow(() -> ResourceNotFoundException.of("ServiceItem", id)))
                .toList();
        ServiceItem serviceItem = services.get(0);
        int durationMinutes = services.stream().mapToInt(ServiceItem::getDurationMinutes).sum();

        // 預約時段必須在「現在的 12 小時後」(或之後)，這條規則本身就涵蓋了「不能預約現在以前的時段」
        LocalDateTime reservationDateTime = LocalDateTime.of(reservationDate, timeSlotStart);
        if (reservationDateTime.isBefore(LocalDateTime.now().plusHours(BusinessHours.MIN_LEAD_HOURS))) {
            throw new BusinessException("預約時段須在 " + BusinessHours.MIN_LEAD_HOURS + " 小時後，請選擇更晚的日期或時段");
        }

        if (!BusinessHours.onSlot(timeSlotStart)) {
            throw new BusinessException("預約時段須以 " + BusinessHours.SLOT_STEP_MINUTES + " 分鐘為單位，請重新選擇時段");
        }

        if (closedDateRepository.existsByBranchIdAndClosedDate(member.getBranchId(), reservationDate)) {
            throw new BusinessException("該日為休息日，不開放預約，請改選其他日期");
        }

        // 服務必須整段落在當天有營業的班別內（不能跨午休、超過下班，也不能落在休息的班別）
        if (!BusinessHours.fits(sessionOverrideRepository.overridesFor(member.getBranchId(), reservationDate), timeSlotStart, durationMinutes)) {
            throw new BusinessException("此時段無法預約（該班別休息，或服務時間超過下班／午休時間），請改選其他時段");
        }

        Employee employee = null;
        LocalTime timeSlotEnd = timeSlotStart.plusMinutes(durationMinutes);

        // 同一台車不能在重疊的時段重複預約（已取消的不算）
        if (reservationRepository.countVehicleOverlapping(vehicleId, reservationDate, timeSlotStart, timeSlotEnd) > 0) {
            throw new BusinessException("這台車在此時段已有預約，請改選其他時段或車輛");
        }

        if (employeeId != null) {
            // 鎖住員工，避免兩筆預約同時指定同一位員工的重疊時段
            employee = employeeRepository.findByIdForUpdate(employeeId)
                    .filter(e -> branchId.equals(e.getBranchId()))
                    .orElseThrow(() -> ResourceNotFoundException.of("Employee", employeeId));

            // 時段重疊就算衝突（不只是開始時間相同），和後台指派員工的判斷一致
            if (reservationRepository.countEmployeeOverlapping(
                    employeeId, reservationDate, timeSlotStart, timeSlotEnd, -1L) > 0) {
                throw new BusinessException("該員工在此時段已有預約");
            }
            if (walkInOrderRepository.countEmployeeActiveOverlapping(
                    employeeId, reservationDate, timeSlotStart, timeSlotEnd) > 0) {
                throw new BusinessException("該員工在此時段有現場訂單");
            }
        }

        // 車位檢查：先鎖住該區（避免同時搶最後一個車位），再確認啟用中且此時段還有空位
        ParkingZone zone = parkingZoneRepository.findByIdForUpdate(zoneId)
                .filter(z -> branchId.equals(z.getBranchId()))
                .orElseThrow(() -> ResourceNotFoundException.of("ParkingZone", zoneId));
        if (zone.getStatus() == null || zone.getStatus() != 1) {
            throw new BusinessException("此車位區目前未開放預約");
        }
        // 已用車位 = 線上預約 + 還沒完成的現場單（兩邊共用名額）
        long used = reservationRepository.countOverlapping(zoneId, reservationDate, timeSlotStart, timeSlotEnd)
                + walkInOrderRepository.countActiveInZoneOverlapping(zoneId, reservationDate, timeSlotStart, timeSlotEnd);
        if (used >= zone.getCapacity()) {
            throw new BusinessException("該區在此時段已無空車位，請改選其他區或時段");
        }

        BigDecimal totalAmount = services.stream().map(ServiceItem::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);

        MemberCoupon memberCoupon = null;
        if (couponId != null) {
            memberCoupon = memberCouponRepository.findById(couponId)
                    .orElseThrow(() -> ResourceNotFoundException.of("MemberCoupon", couponId));
            if (memberCoupon.getMember() == null || !memberCoupon.getMember().getId().equals(memberId)) {
                throw new BusinessException("這不是您的優惠券");
            }
            if (memberCoupon.getIsUsed() == 1) {
                throw new BusinessException("此優惠券已被使用");
            }
            if (memberCoupon.getRedeemStartedAt() != null) {
                throw new BusinessException("此優惠券正在現場使用中，無法用於預約");
            }
            Coupon coupon = memberCoupon.getCoupon();
            if (coupon.getStatus() == 0 || coupon.getEndDate().isBefore(LocalDate.now())) {
                throw new BusinessException("優惠券已失效");
            }
            // 開始日當天就能使用；和上面的過期檢查用同一個「今天」（程式啟動時已固定為台北時區）
            if (coupon.getStartDate() != null && coupon.getStartDate().isAfter(LocalDate.now())) {
                throw new BusinessException("優惠券尚未生效");
            }
            if (totalAmount.compareTo(coupon.getMinAmount()) < 0) {
                throw new BusinessException("未達優惠券最低使用金額");
            }
            totalAmount = applyDiscount(totalAmount, coupon);
            // 條件更新：只有「未使用、沒在現場出示中」才改成已使用；同一張券同時被兩筆預約使用時只有一筆會成功
            if (memberCouponRepository.markUsedIfAvailable(couponId, LocalDateTime.now()) == 0) {
                throw new BusinessException("此優惠券已被使用");
            }
        }

        Reservation reservation = Reservation.builder()
                .member(member)
                .vehicle(vehicle)
                .serviceItem(serviceItem)
                .services(new java.util.ArrayList<>(services))
                .employee(employee)
                .branchId(branchId)
                .branch(branchRepository.getReferenceById(branchId))
                .zone(zone)
                .reservationDate(reservationDate)
                .timeSlotStart(timeSlotStart)
                .timeSlotEnd(timeSlotEnd)
                .status(ReservationStatus.PENDING)
                .totalAmount(totalAmount)
                .coupon(memberCoupon != null ? memberCoupon.getCoupon() : null)
                .remark(remark)
                .build();

        // 剛建立還是待確認，不寄信；變成已確認時才寄（見 ReservationMailNotifier.reservationConfirmed）
        return reservationRepository.save(reservation);
    }

    private static String statusText(ReservationStatus status) {
        return switch (status) {
            case PENDING -> "待確認";
            case CONFIRMED -> "已確認";
            case IN_PROGRESS -> "服務中";
            case COMPLETED -> "已完成";
            case CANCELLED -> "已取消";
        };
    }

    private BigDecimal applyDiscount(BigDecimal amount, Coupon coupon) {
        if (coupon.getDiscountType() == DiscountType.FIXED) {
            BigDecimal result = amount.subtract(coupon.getDiscountValue());
            return result.max(BigDecimal.ZERO);
        } else { // PERCENTAGE，discountValue 以「折扣百分比」儲存，例如 90 代表 9 折
            BigDecimal rate = coupon.getDiscountValue().divide(BigDecimal.valueOf(100));
            return amount.multiply(rate);
        }
    }

    @Override
    public Reservation confirm(Long reservationId, Long employeeId) {
        Reservation reservation = getById(reservationId);
        // 只有待確認（或已確認、重新指定員工）可以確認；已取消、服務中、已完成的不能被改回已確認
        if (reservation.getStatus() != ReservationStatus.PENDING && reservation.getStatus() != ReservationStatus.CONFIRMED) {
            throw new BusinessException("此預約目前為「" + statusText(reservation.getStatus()) + "」，無法確認，請重新整理");
        }
        if (employeeId != null) {
            Employee employee = employeeRepository.findById(employeeId)
                    .filter(e -> reservation.getBranchId().equals(e.getBranchId()))
                    .orElseThrow(() -> ResourceNotFoundException.of("Employee", employeeId));
            reservation.setEmployee(employee);
        }
        boolean wasPending = reservation.getStatus() == ReservationStatus.PENDING;
        reservation.setStatus(ReservationStatus.CONFIRMED);
        Reservation saved = reservationRepository.save(reservation);
        if (wasPending) {
            mailNotifier.reservationConfirmed(saved, saved.getPayments());
        }
        return saved;
    }

    @Override
    public Reservation assignEmployee(Long reservationId, Long employeeId) {
        Reservation reservation = getById(reservationId);
        requireAssignable(reservation);
        if (employeeId == null) {
            reservation.setEmployee(null);
        } else {
            Employee employee = employeeRepository.findById(employeeId)
                    .filter(e -> reservation.getBranchId().equals(e.getBranchId()))
                    .orElseThrow(() -> ResourceNotFoundException.of("Employee", employeeId));
            String reason = unassignableReason(reservation, employee);
            if (reason != null) {
                throw new BusinessException(reason);
            }
            reservation.setEmployee(employee);
        }
        return reservationRepository.save(reservation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Employee> listAssignableEmployees(Long reservationId) {
        Reservation reservation = getById(reservationId);
        requireAssignable(reservation);
        return employeeRepository.findByBranchIdAndStatus(reservation.getBranchId(), 1).stream()
                .filter(e -> unassignableReason(reservation, e) == null)
                .toList();
    }

    private void requireAssignable(Reservation reservation) {
        ReservationStatus status = reservation.getStatus();
        if (status == ReservationStatus.CANCELLED || status == ReservationStatus.COMPLETED) {
            throw new BusinessException("已取消或已完成的預約無法指派員工");
        }
    }

    /** 不能指派的原因；可以指派時回傳 null。目前已指派的員工不算跟自己衝突 */
    private String unassignableReason(Reservation r, Employee employee) {
        if (employee.getStatus() == null || employee.getStatus() != 1) {
            return "該員工已停用，無法指派";
        }
        // 預約含多項服務時，員工必須每一項都會做
        boolean canDoAll = r.allServices().stream()
                .allMatch(rs -> employee.getServiceItems().stream().anyMatch(s -> s.getId().equals(rs.getId())));
        if (!canDoAll) {
            return "該員工無法提供此預約的全部服務項目";
        }
        boolean working = employeeScheduleRepository
                .findByEmployeeIdAndWorkDate(employee.getId(), r.getReservationDate()).stream()
                .anyMatch(s -> s.getStatus() == 1
                        && !r.getTimeSlotStart().isBefore(s.getStartTime())
                        && r.getTimeSlotStart().isBefore(s.getEndTime()));
        if (!working) {
            return "該員工在此時段沒有排班或正在請假";
        }
        if (reservationRepository.countEmployeeOverlapping(employee.getId(), r.getReservationDate(),
                r.getTimeSlotStart(), r.getTimeSlotEnd(), r.getId()) > 0) {
            return "該員工在此時段已有其他預約";
        }
        if (walkInOrderRepository.countEmployeeActiveOverlapping(employee.getId(), r.getReservationDate(),
                r.getTimeSlotStart(), r.getTimeSlotEnd()) > 0) {
            return "該員工在此時段有現場訂單";
        }
        return null;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED) // PaymentLock 需要
    public Reservation cancel(Long reservationId, StoreCancelOperator operator) {
        return cancel(reservationId, CancelReason.STORE, operator);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED) // PaymentLock 需要
    public Reservation cancelByMember(Long reservationId) {
        return cancel(reservationId, CancelReason.MEMBER, null);
    }

    @Override
    public boolean isSelfCancelClosed(Reservation reservation) {
        return SelfCancelPolicy.isClosed(reservation, LocalDateTime.now(clock));
    }

    /** operator 只有店家取消時才有，其餘為 null */
    private Reservation cancel(Long reservationId, CancelReason reason, StoreCancelOperator operator) {
        Reservation reservation = getById(reservationId);
        // 和付款成功通知互斥：不會把剛付款成功的單蓋成作廢而漏退款
        List<Payment> payments = paymentLock.lock(reservation);
        if (reservation.getStatus() == ReservationStatus.COMPLETED) {
            throw new BusinessException("已完成的預約無法取消");
        }
        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            return reservation; // 已經取消（例如兩邊同時按取消）：不重複退款、不重複寄信，也不覆蓋取消紀錄
        }
        if (reason == CancelReason.MEMBER) {
            // 拿到鎖之後才看時間，且在退款之前就擋下
            String rejectReason = SelfCancelPolicy.rejectReason(reservation, LocalDateTime.now(clock));
            if (rejectReason != null) {
                throw new BusinessException(rejectReason);
            }
        }
        if (operator != null) {
            recordOperator(reservation, operator); // 員工不符時要在退款之前就擋下
        }
        refundOrVoidPayments(payments);
        return markCancelled(reservation, reason, payments);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED) // PaymentLock 需要
    public boolean cancelIfStillUnpaid(Long reservationId) {
        Reservation reservation = getById(reservationId);
        List<Payment> payments = paymentLock.lock(reservation);
        if (reservation.getStatus() != ReservationStatus.PENDING
                || payments.stream().anyMatch(p -> p.getPaymentStatus() == PaymentStatus.PAID)) {
            return false;
        }
        refundOrVoidPayments(payments); // 沒有已付款單，這裡只會作廢未付款單
        markCancelled(reservation, CancelReason.UNPAID_TIMEOUT, payments);
        return true;
    }

    private void recordOperator(Reservation reservation, StoreCancelOperator operator) {
        if (operator.employeeId() != null) {
            Employee employee = employeeRepository.findById(operator.employeeId())
                    .filter(e -> reservation.getBranchId().equals(e.getBranchId()))
                    .filter(e -> Integer.valueOf(1).equals(e.getStatus()))
                    .orElseThrow(() -> new BusinessException("操作人不存在或已離職，請重新選擇操作人"));
            reservation.setCancelledByEmployeeId(employee.getId());
            reservation.setCancelledByEmployeeName(employee.getName());
        }
        reservation.setCancelledByAdminId(operator.adminId());
        reservation.setCancelledByAccountName(operator.accountName());
    }

    /** 改成已取消、記錄來源與時間並寄通知信；呼叫前已鎖住預約並確認還沒取消，所以每筆預約只會寄一次 */
    private Reservation markCancelled(Reservation reservation, CancelReason reason, List<Payment> payments) {
        reservation.setStatus(ReservationStatus.CANCELLED);
        reservation.setCancelSource(reason);
        reservation.setCancelledAt(LocalDateTime.now(clock));
        Reservation saved = reservationRepository.save(reservation);
        mailNotifier.reservationCancelled(saved, reason, payments);
        return saved;
    }

    /**
     * 取消預約時處理付款單：
     * 信用卡、LINE Pay 已付款 → 線上退款（失敗會丟例外，預約不會被取消）；
     * 未付款的線上付款單 → 作廢；現場現金／ATM 已付款 → 無法線上退款，保留 PAID 由店家手動處理。
     */
    private void refundOrVoidPayments(List<Payment> payments) {
        for (Payment payment : payments) {
            if (payment.getPaymentStatus() == PaymentStatus.PAID && payment.supportsOnlineRefund()) {
                if (PaymentProviders.LINE_PAY.equals(payment.getProvider())) {
                    linePayService.refund(payment);
                } else {
                    newebPayService.refundCreditCard(payment);
                }
                payment.setPaymentStatus(PaymentStatus.REFUNDED);
            } else if (payment.getPaymentStatus() == PaymentStatus.UNPAID) {
                payment.setPaymentStatus(PaymentStatus.FAILED);
            }
        }
    }

    @Override
    public Reservation complete(Long reservationId) {
        Reservation reservation = getById(reservationId);
        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            throw new BusinessException("此預約已取消，無法標記完成，請重新整理");
        }
        if (reservation.getStatus() == ReservationStatus.COMPLETED) {
            return reservation;
        }
        reservation.setStatus(ReservationStatus.COMPLETED);
        return reservationRepository.save(reservation);
    }

    @Override
    @Transactional(readOnly = true)
    public Reservation getById(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Reservation", id));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Reservation> listByMember(Long memberId, Pageable pageable) {
        return reservationRepository.findByMemberId(memberId, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Reservation> listByMember(Long memberId, List<ReservationStatus> statuses, Pageable pageable) {
        if (statuses == null || statuses.isEmpty()) {
            return reservationRepository.findByMemberId(memberId, pageable);
        }
        return reservationRepository.findByMemberIdAndStatusIn(memberId, statuses, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Reservation> listForMember(Long memberId, List<ReservationStatus> statuses, Pageable pageable) {
        List<ReservationStatus> wanted = statuses == null || statuses.isEmpty()
                ? List.of(ReservationStatus.values()) : statuses;
        return reservationRepository.findForMember(memberId, wanted, LocalDate.now(clock),
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reservation> listByDate(Long branchId, LocalDate date) {
        return reservationRepository.findByDate(date, branchId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reservation> listByDateRange(Long branchId, LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new BusinessException("開始日期不能晚於結束日期");
        }
        return reservationRepository.findByDateRange(startDate, endDate, branchId);
    }
}
