package com.carwash.service.impl;

import com.carwash.constant.DiscountType;
import com.carwash.constant.ReservationStatus;
import com.carwash.entity.*;
import com.carwash.service.LinePayService;
import com.carwash.service.NewebPayService;
import com.carwash.service.ReservationMailNotifier;
import com.carwash.service.StoreCancelOperator;
import com.carwash.exception.BusinessException;
import com.carwash.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceImplTest {

    private static final StoreCancelOperator OPERATOR = new StoreCancelOperator(1L, "staff", null);

    @Mock
    private com.carwash.repository.BranchRepository branchRepository;

    @Mock private ReservationRepository reservationRepository;
    @Mock private MemberRepository memberRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private ServiceItemRepository serviceItemRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private MemberCouponRepository memberCouponRepository;
    @Mock private ParkingZoneRepository parkingZoneRepository;
    @Mock private ClosedDateRepository closedDateRepository;
    @Mock private SessionOverrideRepository sessionOverrideRepository;
    @Mock private NewebPayService newebPayService;
    @Mock private LinePayService linePayService;
    @Mock private WalkInOrderRepository walkInOrderRepository;
    @Mock private ReservationMailNotifier mailNotifier;
    @Mock private com.carwash.service.PaymentLock paymentLock;
    @org.mockito.Spy private java.time.Clock clock = java.time.Clock.systemDefaultZone();

    @InjectMocks
    private ReservationServiceImpl reservationService;

    private Member member;
    private Vehicle vehicle;
    private ServiceItem serviceItem;
    private Employee employee;
    private ParkingZone zone;
    // 用相對「現在」的未來日期，確保不管測試什麼時候跑，都遠遠超過 12 小時的預約門檻
    private final LocalDate date = LocalDate.now().plusDays(2);
    private final LocalTime startTime = LocalTime.of(10, 0);

    @BeforeEach
    void setUp() {
        member = Member.builder().id(1L).username("member1").phone("0912345678").build();
        vehicle = Vehicle.builder().id(1L).member(member).plateNumber("ABC-1234").build();
        serviceItem = ServiceItem.builder().id(1L).name("精緻洗車").price(new BigDecimal("300")).durationMinutes(30).build();
        employee = Employee.builder().id(1L).name("小明").status(1).build();
        zone = ParkingZone.builder().id(1L).name("A 區").capacity(2).status(1).build();

        lenient().when(paymentLock.lock(any())).thenAnswer(inv -> ((Reservation) inv.getArgument(0)).getPayments());
        lenient().when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        lenient().when(vehicleRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(vehicle));
        lenient().when(memberCouponRepository.markUsedIfAvailable(anyLong(), any())).thenReturn(1);
        lenient().when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(serviceItem));
        lenient().when(parkingZoneRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(zone));
    }

    @Test
    void createReservation_withoutEmployeeOrCoupon_success() {
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        Reservation result = reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, "備註");

        assertThat(result.getTotalAmount()).isEqualByComparingTo("300");
        assertThat(result.getStatus()).isEqualTo(ReservationStatus.PENDING);
        assertThat(result.getEmployee()).isNull();
        assertThat(result.getTimeSlotEnd()).isEqualTo(LocalTime.of(10, 30));
        verifyNoInteractions(mailNotifier); // 待確認時不寄信
    }

    @Test
    void confirm_pendingReservation_sendsConfirmedMail() {
        Reservation r = Reservation.builder().id(5L).member(member).status(ReservationStatus.PENDING).build();
        when(reservationRepository.findById(5L)).thenReturn(Optional.of(r));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        reservationService.confirm(5L, null);

        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        verify(mailNotifier).reservationConfirmed(r, r.getPayments());
    }

    @Test
    void confirm_alreadyConfirmed_doesNotSendAgain() {
        Reservation r = Reservation.builder().id(5L).member(member).status(ReservationStatus.CONFIRMED).build();
        when(reservationRepository.findById(5L)).thenReturn(Optional.of(r));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        reservationService.confirm(5L, null);
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        reservationService.confirm(5L, 1L); // 已確認後改派員工

        assertThat(r.getEmployee()).isEqualTo(employee);
        verifyNoInteractions(mailNotifier);
    }

    @Test
    void createReservation_multipleServices_sumsPriceAndDuration_firstIsPrimary() {
        ServiceItem wax = ServiceItem.builder().id(2L).name("打蠟").price(new BigDecimal("500")).durationMinutes(60).build();
        when(serviceItemRepository.findById(2L)).thenReturn(Optional.of(wax));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        // 使用者從「打蠟」按立即預約，再加選洗車；重複的 id 只算一次
        Reservation result = reservationService.createReservation(
                1L, 1L, java.util.List.of(2L, 1L, 2L), null, 1L, date, startTime, null, null);

        assertThat(result.getServiceItem().getId()).isEqualTo(2L);
        assertThat(result.getServices()).extracting(ServiceItem::getId).containsExactly(2L, 1L);
        assertThat(result.getTotalAmount()).isEqualByComparingTo("800");
        assertThat(result.getTimeSlotEnd()).isEqualTo(LocalTime.of(11, 30));
        assertThat(result.serviceNames()).isEqualTo("打蠟、精緻洗車");
    }

    @Test
    void createReservation_recordsMemberBranch() {
        member.setBranchId(2L);
        serviceItem.setBranchId(2L);
        zone.setBranchId(2L);
        when(closedDateRepository.existsByBranchIdAndClosedDate(2L, date)).thenReturn(false);
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        Reservation result = reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null);

        assertThat(result.getBranchId()).isEqualTo(2L);
    }

    @Test
    void createReservation_serviceOfAnotherBranch_rejected() {
        member.setBranchId(2L);   // 服務項目是總店（預設分店 1）的，會員是分店 2 的

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null))
                .isInstanceOf(com.carwash.exception.ResourceNotFoundException.class);
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_zoneOfAnotherBranch_rejected() {
        member.setBranchId(2L);
        serviceItem.setBranchId(2L);   // 服務與會員同店，但車位區屬於總店

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null))
                .isInstanceOf(com.carwash.exception.ResourceNotFoundException.class);
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_employeeOfAnotherBranch_rejected() {
        member.setBranchId(2L);
        serviceItem.setBranchId(2L);
        zone.setBranchId(2L);
        when(employeeRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(employee));   // 員工屬於總店

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), 1L, 1L, date, startTime, null, null))
                .isInstanceOf(com.carwash.exception.ResourceNotFoundException.class);
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_memberWithoutPhone_throwsBusinessException() {
        member.setPhone(null); // LINE 登入建立的會員

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("手機");
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_noService_throwsBusinessException() {
        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(), null, 1L, date, startTime, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("服務項目");
    }

    @Test
    void createReservation_zoneFull_throwsBusinessException() {
        when(reservationRepository.countOverlapping(eq(1L), eq(date), eq(startTime), any(LocalTime.class)))
                .thenReturn(2L); // capacity = 2，已滿

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("無空車位");

        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_walkInOrdersShareZoneCapacity() {
        // 預約 1 筆 + 還沒完成的現場單 1 筆 = 2，capacity = 2 → 已滿
        when(reservationRepository.countOverlapping(eq(1L), eq(date), eq(startTime), any(LocalTime.class)))
                .thenReturn(1L);
        when(walkInOrderRepository.countActiveInZoneOverlapping(eq(1L), eq(date), eq(startTime), any(LocalTime.class)))
                .thenReturn(1L);

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("無空車位");

        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_vehicleAlreadyBooked_throwsBusinessException() {
        when(reservationRepository.countVehicleOverlapping(eq(1L), eq(date), eq(startTime), any(LocalTime.class)))
                .thenReturn(1L);

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("這台車");

        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_closedDate_throwsBusinessException() {
        when(closedDateRepository.existsByBranchIdAndClosedDate(1L, date)).thenReturn(true);

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("休息日");

        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_serviceEndsAfterClosingTime_throwsBusinessException() {
        // 30 分鐘的服務，16:40 開始會做到 17:10，超過下午班下班時間
        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, LocalTime.of(16, 40), null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("無法預約");

        verify(reservationRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"10:05", "10:11", "10:59", "10:10:01", "10:10:00.000000001"})
    void createReservation_startNotOnTenMinuteSlot_throwsBusinessException(String start) {
        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, LocalTime.parse(start), null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("10 分鐘為單位");

        verify(reservationRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"08:00", "10:10", "10:20", "10:30", "11:30", "16:30"})
    void createReservation_startOnTenMinuteSlot_success(String start) {
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        Reservation result = reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, LocalTime.parse(start), null, null);

        assertThat(result.getTimeSlotStart()).isEqualTo(LocalTime.parse(start));
    }

    @Test
    void createReservation_crossesLunchBreak_throwsBusinessException() {
        // 30 分鐘的服務，11:40 開始會做到 12:10，跨到午休
        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, LocalTime.of(11, 40), null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("無法預約");
    }

    @Test
    void createReservation_eveningClosedByDefault_throwsBusinessException() {
        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, LocalTime.of(19, 0), null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("無法預約");
    }

    @Test
    void createReservation_eveningOpened_success() {
        when(sessionOverrideRepository.overridesFor(1L, date)).thenReturn(
                java.util.Map.of(com.carwash.constant.ShiftPeriod.EVENING, true));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        Reservation result = reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, LocalTime.of(19, 0), null, null);

        assertThat(result.getTimeSlotEnd()).isEqualTo(LocalTime.of(19, 30));
    }

    @Test
    void createReservation_morningOff_throwsBusinessException() {
        when(sessionOverrideRepository.overridesFor(1L, date)).thenReturn(
                java.util.Map.of(com.carwash.constant.ShiftPeriod.MORNING, false));

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null)) // 10:00 落在休息的上午
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("無法預約");

        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_zoneInactive_throwsBusinessException() {
        zone.setStatus(0);

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未開放");

        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_lastBayFree_success() {
        when(reservationRepository.countOverlapping(eq(1L), eq(date), eq(startTime), any(LocalTime.class)))
                .thenReturn(1L); // capacity = 2，還剩 1 個
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        Reservation result = reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, null, null);

        assertThat(result.getZone()).isEqualTo(zone);
    }

    @Test
    void createReservation_lessThan12HoursAhead_throwsBusinessException() {
        LocalDateTime tooSoon = LocalDateTime.now().plusHours(1);

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, tooSoon.toLocalDate(), tooSoon.toLocalTime(), null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("12 小時");

        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_employeeTimeSlotConflict_throwsBusinessException() {
        when(employeeRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(employee));
        // 10:00～10:30 和既有預約重疊（不必開始時間相同）
        when(reservationRepository.countEmployeeOverlapping(1L, date, startTime, LocalTime.of(10, 30), -1L)).thenReturn(1L);

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), 1L, 1L, date, startTime, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已有預約");

        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_withFixedCoupon_appliesDiscount() {
        Coupon coupon = Coupon.builder()
                .id(1L).code("SAVE50").discountType(DiscountType.FIXED)
                .discountValue(new BigDecimal("50")).minAmount(BigDecimal.ZERO)
                .endDate(LocalDate.of(2099, 1, 1)).status(1).build();
        MemberCoupon memberCoupon = MemberCoupon.builder().id(10L).member(member).coupon(coupon).isUsed(0).build();

        when(memberCouponRepository.findById(10L)).thenReturn(Optional.of(memberCoupon));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        Reservation result = reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, 10L, null);

        assertThat(result.getTotalAmount()).isEqualByComparingTo("250"); // 300 - 50
        verify(memberCouponRepository).markUsedIfAvailable(eq(10L), any());
    }

    @Test
    void createReservation_withPercentageCoupon_appliesDiscount() {
        // discountValue = 90 代表 9 折
        Coupon coupon = Coupon.builder()
                .id(2L).code("90OFF").discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("90")).minAmount(BigDecimal.ZERO)
                .endDate(LocalDate.of(2099, 1, 1)).status(1).build();
        MemberCoupon memberCoupon = MemberCoupon.builder().id(11L).member(member).coupon(coupon).isUsed(0).build();

        when(memberCouponRepository.findById(11L)).thenReturn(Optional.of(memberCoupon));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        Reservation result = reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, 11L, null);

        assertThat(result.getTotalAmount()).isEqualByComparingTo("270.0"); // 300 * 0.9
    }

    private MemberCoupon fixedCouponStarting(LocalDate startDate) {
        Coupon coupon = Coupon.builder().id(5L).discountType(DiscountType.FIXED)
                .discountValue(BigDecimal.TEN).minAmount(BigDecimal.ZERO)
                .startDate(startDate).endDate(LocalDate.now().plusDays(30)).status(1).build();
        MemberCoupon memberCoupon = MemberCoupon.builder().id(15L).member(member).coupon(coupon).isUsed(0).build();
        when(memberCouponRepository.findById(15L)).thenReturn(Optional.of(memberCoupon));
        return memberCoupon;
    }

    @Test
    void createReservation_couponNotStarted_throwsAndDoesNotUseCoupon() {
        fixedCouponStarting(LocalDate.now().plusDays(1));
        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, 15L, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("尚未生效");

        verify(memberCouponRepository, never()).markUsedIfAvailable(anyLong(), any());
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_couponStartsToday_canBeUsed() {
        fixedCouponStarting(LocalDate.now());
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        reservationService.createReservation(1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, 15L, null);

        verify(memberCouponRepository).markUsedIfAvailable(eq(15L), any());
    }

    @Test
    void createReservation_usedCoupon_throwsBusinessException() {
        Coupon coupon = Coupon.builder().id(3L).discountType(DiscountType.FIXED)
                .discountValue(BigDecimal.TEN).build();
        MemberCoupon memberCoupon = MemberCoupon.builder().id(12L).member(member).coupon(coupon).isUsed(1).build();

        when(memberCouponRepository.findById(12L)).thenReturn(Optional.of(memberCoupon));

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, 12L, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已被使用");
    }

    @Test
    void createReservation_couponTakenConcurrently_throwsAndDoesNotSave() {
        Coupon coupon = Coupon.builder().id(1L).discountType(DiscountType.FIXED)
                .discountValue(new BigDecimal("50")).minAmount(BigDecimal.ZERO)
                .endDate(LocalDate.of(2099, 1, 1)).status(1).build();
        MemberCoupon memberCoupon = MemberCoupon.builder().id(13L).member(member).coupon(coupon).isUsed(0).build();
        when(memberCouponRepository.findById(13L)).thenReturn(Optional.of(memberCoupon));
        // 讀的時候還沒用，條件更新時已被另一筆預約用掉
        when(memberCouponRepository.markUsedIfAvailable(eq(13L), any())).thenReturn(0);

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, 13L, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已被使用");
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_otherMembersCoupon_throwsBusinessException() {
        Member other = Member.builder().id(2L).build();
        Coupon coupon = Coupon.builder().id(1L).discountType(DiscountType.FIXED).discountValue(BigDecimal.TEN).build();
        MemberCoupon memberCoupon = MemberCoupon.builder().id(14L).member(other).coupon(coupon).isUsed(0).build();
        when(memberCouponRepository.findById(14L)).thenReturn(Optional.of(memberCoupon));

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 1L, java.util.List.of(1L), null, 1L, date, startTime, 14L, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不是您的優惠券");
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void createReservation_otherMembersVehicle_throwsBusinessException() {
        Vehicle othersCar = Vehicle.builder().id(2L).member(Member.builder().id(2L).build()).plateNumber("XYZ-9999").build();
        when(vehicleRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(othersCar));

        assertThatThrownBy(() -> reservationService.createReservation(
                1L, 2L, java.util.List.of(1L), null, 1L, date, startTime, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不屬於此會員");
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void confirm_cancelledReservation_throwsAndKeepsCancelled() {
        Reservation r = Reservation.builder().id(5L).member(member).status(ReservationStatus.CANCELLED).build();
        when(reservationRepository.findById(5L)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> reservationService.confirm(5L, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已取消");
        assertThat(r.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void complete_cancelledReservation_throwsBusinessException() {
        Reservation r = Reservation.builder().id(5L).member(member).status(ReservationStatus.CANCELLED).build();
        when(reservationRepository.findById(5L)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> reservationService.complete(5L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已取消");
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void cancel_alreadyCancelled_doesNotRefundAgain() {
        Reservation r = Reservation.builder().id(5L).member(member).status(ReservationStatus.CANCELLED).build();
        when(reservationRepository.findById(5L)).thenReturn(Optional.of(r));

        Reservation result = reservationService.cancel(5L, OPERATOR);

        assertThat(result.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        verify(reservationRepository, never()).save(any());
        verifyNoInteractions(newebPayService, linePayService, mailNotifier);
    }

    @Test
    void cancel_completedReservation_throwsBusinessException() {
        Reservation reservation = Reservation.builder()
                .id(1L).status(ReservationStatus.COMPLETED).build();
        when(reservationRepository.findById(1L)).thenReturn(Optional.of(reservation));

        assertThatThrownBy(() -> reservationService.cancel(1L, OPERATOR))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("無法取消");
    }

    @Test
    void cancel_pendingReservation_success() {
        Reservation reservation = Reservation.builder()
                .id(1L).status(ReservationStatus.PENDING).build();
        when(reservationRepository.findById(1L)).thenReturn(Optional.of(reservation));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        Reservation result = reservationService.cancel(1L, OPERATOR);

        assertThat(result.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    private Reservation reservationWithPaidCard() {
        Reservation reservation = Reservation.builder()
                .id(1L).status(ReservationStatus.CONFIRMED).build();
        Payment payment = Payment.builder()
                .reservation(reservation)
                .amount(new BigDecimal("500"))
                .paymentMethod(com.carwash.constant.PaymentMethod.CREDIT_CARD)
                .paymentStatus(com.carwash.constant.PaymentStatus.PAID)
                .provider(com.carwash.constant.PaymentProviders.NEWEBPAY)
                .merchantOrderNo("CW1")
                .build();
        reservation.getPayments().add(payment);
        return reservation;
    }

    @Test
    void cancel_paidCreditCard_refundsOnline() {
        Reservation reservation = reservationWithPaidCard();
        when(reservationRepository.findById(1L)).thenReturn(Optional.of(reservation));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> inv.getArgument(0));

        Reservation result = reservationService.cancel(1L, OPERATOR);

        verify(newebPayService).refundCreditCard(reservation.getPayments().get(0));
        assertThat(result.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(reservation.getPayments().get(0).getPaymentStatus())
                .isEqualTo(com.carwash.constant.PaymentStatus.REFUNDED);
    }

    @Test
    void cancel_refundFails_reservationStaysUncancelled() {
        Reservation reservation = reservationWithPaidCard();
        when(reservationRepository.findById(1L)).thenReturn(Optional.of(reservation));
        doThrow(new BusinessException("信用卡退款失敗")).when(newebPayService).refundCreditCard(any());

        assertThatThrownBy(() -> reservationService.cancel(1L, OPERATOR)).isInstanceOf(BusinessException.class);

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        verify(reservationRepository, never()).save(any(Reservation.class));
    }
}
