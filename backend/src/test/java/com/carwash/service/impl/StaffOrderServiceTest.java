package com.carwash.service.impl;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.WalkInOrderStatus;
import com.carwash.controller.dto.StaffOrderRequests;
import com.carwash.entity.ServiceItem;
import com.carwash.entity.WalkInOrder;
import com.carwash.exception.BusinessException;
import com.carwash.entity.Employee;
import com.carwash.entity.Member;
import com.carwash.entity.ParkingZone;
import com.carwash.exception.ConfirmRequiredException;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.MemberRepository;
import com.carwash.repository.ParkingZoneRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.repository.WalkInOrderRepository;
import com.carwash.service.StaffCustomerService;
import com.carwash.service.StaffOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffOrderServiceTest {

    @Mock
    private WalkInOrderRepository orderRepository;
    @Mock
    private ServiceItemRepository serviceItemRepository;
    @Mock
    private EmployeeRepository employeeRepository;
    @Mock
    private ParkingZoneRepository parkingZoneRepository;
    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private StaffCustomerService customerService;
    @InjectMocks
    private StaffOrderService service;

    private WalkInOrder order;

    @BeforeEach
    void setUp() {
        order = WalkInOrder.builder().id(1L).plateNumber("ABC-123")
                .services(new java.util.ArrayList<>(List.of(
                        ServiceItem.builder().id(1L).name("洗車").price(new BigDecimal("300")).build())))
                .originalAmount(new BigDecimal("300")).discountAmount(new BigDecimal("50"))
                .orderDate(LocalDate.now()).orderTime(LocalTime.NOON).build();
    }

    private void operatorExists() {
        when(employeeRepository.existsByIdAndBranchId(9L, 1L)).thenReturn(true);
    }

    @Test
    void payRejectsNonCash() {
        operatorExists();
        assertThatThrownBy(() -> service.pay(1L, 1L, new StaffOrderRequests.Pay(PaymentMethod.CREDIT_CARD, new BigDecimal("250"), 9L)))
                .isInstanceOf(BusinessException.class).hasMessage("現場僅收現金");
    }

    @Test
    void payRejectsWrongAmount() {
        operatorExists();
        when(orderRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(order));
        assertThatThrownBy(() -> service.pay(1L, 1L, new StaffOrderRequests.Pay(PaymentMethod.CASH, new BigDecimal("300"), 9L)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("不符");
    }

    @Test
    void payRecordsPayableAmountAndCannotBePaidTwice() {
        operatorExists();
        when(orderRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(order));
        service.pay(1L, 1L, new StaffOrderRequests.Pay(PaymentMethod.CASH, new BigDecimal("250"), 9L));
        assertThat(order.getPaidAmount()).isEqualByComparingTo("250");
        assertThat(order.getPaidAt()).isNotNull();
        assertThatThrownBy(() -> service.pay(1L, 1L, new StaffOrderRequests.Pay(PaymentMethod.CASH, new BigDecimal("250"), 9L)))
                .isInstanceOf(BusinessException.class).hasMessage("訂單已收款");
    }

    @Test
    void createWithMultipleServicesSumsPrices_dedupesAndRejectsUnknown() {
        operatorExists();
        ServiceItem wash = ServiceItem.builder().id(1L).name("洗車").price(new BigDecimal("300")).build();
        ServiceItem wax = ServiceItem.builder().id(2L).name("打蠟").price(new BigDecimal("500")).build();
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash));
        when(serviceItemRepository.findById(2L)).thenReturn(Optional.of(wax));
        when(orderRepository.save(any(WalkInOrder.class))).thenAnswer(i -> i.getArgument(0));

        var res = service.create(1L, new StaffOrderRequests.Create("abc-1", null, List.of(2L, 1L, 2L), null, null, 9L));

        assertThat(res.serviceIds()).containsExactly(1L, 2L);
        assertThat(res.serviceName()).isEqualTo("洗車、打蠟");
        assertThat(res.amount()).isEqualByComparingTo("800");

        when(serviceItemRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(1L, new StaffOrderRequests.Create("abc-1", null, List.of(1L, 99L), null, null, 9L)))
                .isInstanceOf(com.carwash.exception.ResourceNotFoundException.class);
    }

    @Test
    void listBetweenResolvesOperatorNames_andValidatesRange() {
        order.setOperatedByEmployeeId(9L);
        LocalDate day = LocalDate.now();
        when(orderRepository.findActiveBetween(day, day, 1L)).thenReturn(List.of(order));
        when(employeeRepository.findAllById(List.of(9L)))
                .thenReturn(List.of(com.carwash.entity.Employee.builder().id(9L).name("小王").build()));

        var rows = service.listBetween(1L, day, day);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).operatorName()).isEqualTo("小王");
        assertThat(rows.get(0).serviceName()).isEqualTo("洗車");
        assertThat(rows.get(0).payableAmount()).isEqualByComparingTo("250");

        assertThatThrownBy(() -> service.listBetween(1L, day, day.minusDays(1))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.listBetween(1L, day, day.plusYears(1).plusDays(1))).isInstanceOf(BusinessException.class);
    }

    @Test
    void payableNeverNegative() {
        order.setDiscountAmount(new BigDecimal("999"));
        assertThat(order.payable()).isEqualByComparingTo("0");
    }

    @Test
    void statusMustAdvanceOneStepAndNeedsPaymentToComplete() {
        operatorExists();
        when(orderRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(order));
        assertThatThrownBy(() -> service.changeStatus(1L, 1L, new StaffOrderRequests.ChangeStatus(WalkInOrderStatus.COMPLETED, 9L)))
                .isInstanceOf(BusinessException.class);
        service.changeStatus(1L, 1L, new StaffOrderRequests.ChangeStatus(WalkInOrderStatus.IN_PROGRESS, 9L));
        assertThatThrownBy(() -> service.changeStatus(1L, 1L, new StaffOrderRequests.ChangeStatus(WalkInOrderStatus.COMPLETED, 9L)))
                .hasMessage("訂單尚未收款，不能完成");
    }

    @Test
    void completedOrderCannotBeDeleted_andDeleteIsSoft() {
        operatorExists();
        when(orderRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(order));
        service.delete(1L, 1L, 9L);
        assertThat(order.isDeleted()).isTrue();

        order.setDeleted(false);
        order.setStatus(WalkInOrderStatus.COMPLETED);
        assertThatThrownBy(() -> service.delete(1L, 1L, 9L)).hasMessage("已完成的訂單不能修改或刪除");
    }

    // ---------------- 現場單和線上預約共用車位 ----------------

    private ServiceItem wash30() {
        return ServiceItem.builder().id(1L).name("洗車").price(new BigDecimal("300")).durationMinutes(30).build();
    }

    private ParkingZone zone(long id, String name, int capacity) {
        return ParkingZone.builder().id(id).name(name).capacity(capacity).status(1).build();
    }

    private StaffOrderRequests.Create createReq(Long zoneId, Long employeeId, Boolean force, String clientId) {
        return new StaffOrderRequests.Create("abc-1", null, List.of(1L), employeeId, null, 9L,
                zoneId, null, force, clientId, null);
    }

    @Test
    void createPicksFirstZoneWithFreeSeat_countingReservationsAndWalkIns() {
        operatorExists();
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash30()));
        ParkingZone a = zone(1L, "A區", 1), b = zone(2L, "B區", 1);
        when(parkingZoneRepository.findByBranchIdAndStatusOrderByIdAsc(1L, 1)).thenReturn(List.of(a, b));
        when(parkingZoneRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(a));
        when(parkingZoneRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(b));
        // A 區被線上預約佔滿，B 區有空
        when(reservationRepository.countActiveOverlapping(anyLong(), any(), any(), any()))
                .thenAnswer(i -> i.getArgument(0).equals(1L) ? 1L : 0L);
        when(orderRepository.save(any(WalkInOrder.class))).thenAnswer(i -> i.getArgument(0));

        var res = service.create(1L, createReq(null, null, null, null));

        assertThat(res.zoneId()).isEqualTo(2L);
        assertThat(res.estimatedEndTime()).isEqualTo(StaffOrderService.endOf(res.time(), 30));
    }

    @Test
    void createWhenAllZonesFull_needsConfirm_thenForceCreates() {
        operatorExists();
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash30()));
        ParkingZone a = zone(1L, "A區", 1);
        when(parkingZoneRepository.findByBranchIdAndStatusOrderByIdAsc(1L, 1)).thenReturn(List.of(a));
        when(parkingZoneRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(a));
        when(orderRepository.countOccupyingZone(eq(1L), any(), any(), anyLong())).thenReturn(1L);

        assertThatThrownBy(() -> service.create(1L, createReq(null, null, null, null)))
                .isInstanceOf(ConfirmRequiredException.class).hasMessageContaining("已滿");
        verify(orderRepository, never()).save(any());

        when(orderRepository.save(any(WalkInOrder.class))).thenAnswer(i -> i.getArgument(0));
        var res = service.create(1L, createReq(null, null, true, null));
        assertThat(res.zoneId()).isEqualTo(1L);
    }

    @Test
    void createWithBusyEmployee_needsConfirm() {
        operatorExists();
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash30()));
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(Employee.builder().id(5L).name("小王").build()));
        when(reservationRepository.countEmployeeActiveOverlapping(eq(5L), any(), any(), any())).thenReturn(1L);

        assertThatThrownBy(() -> service.create(1L, createReq(null, 5L, null, null)))
                .isInstanceOf(ConfirmRequiredException.class).hasMessageContaining("小王");
    }

    @Test
    void createWithSameClientRequestIdReturnsExistingOrder() {
        order.setClientRequestId("tab-1");
        order.setEstimatedEndTime(LocalTime.NOON.plusMinutes(30));
        when(orderRepository.findByClientRequestId("tab-1")).thenReturn(Optional.of(order));

        var res = service.create(1L, createReq(null, null, null, "tab-1"));

        assertThat(res.id()).isEqualTo(1L);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void createLinksMatchedMember() {
        operatorExists();
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash30()));
        Member m = Member.builder().id(7L).username("amy").realName("王小美").build();
        when(customerService.findMember(1L, "ABC-1", null)).thenReturn(Optional.of(m));
        when(orderRepository.save(any(WalkInOrder.class))).thenAnswer(i -> i.getArgument(0));

        var res = service.create(1L, createReq(null, null, null, null));

        assertThat(res.memberId()).isEqualTo(7L);
        assertThat(res.memberName()).isEqualTo("王小美");
    }

    @Test
    void estimatedEndNeverWrapsPastMidnight() {
        assertThat(StaffOrderService.endOf(LocalTime.of(10, 0), 90)).isEqualTo(LocalTime.of(11, 30));
        assertThat(StaffOrderService.endOf(LocalTime.of(23, 30), 60)).isEqualTo(LocalTime.of(23, 59, 59));
        assertThat(StaffOrderService.endOf(LocalTime.of(10, 0), 0)).isEqualTo(LocalTime.of(10, 1));
    }
}
