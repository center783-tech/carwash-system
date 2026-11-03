package com.carwash.service.impl;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.WalkInOrderStatus;
import com.carwash.controller.dto.StaffOrderRequests;
import com.carwash.entity.ServiceItem;
import com.carwash.entity.WalkInOrder;
import com.carwash.exception.BusinessException;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.repository.WalkInOrderRepository;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffOrderServiceTest {

    @Mock
    private WalkInOrderRepository orderRepository;
    @Mock
    private ServiceItemRepository serviceItemRepository;
    @Mock
    private EmployeeRepository employeeRepository;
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
        when(employeeRepository.existsById(9L)).thenReturn(true);
    }

    @Test
    void payRejectsNonCash() {
        operatorExists();
        assertThatThrownBy(() -> service.pay(1L, new StaffOrderRequests.Pay(PaymentMethod.CREDIT_CARD, new BigDecimal("250"), 9L)))
                .isInstanceOf(BusinessException.class).hasMessage("現場僅收現金");
    }

    @Test
    void payRejectsWrongAmount() {
        operatorExists();
        when(orderRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(order));
        assertThatThrownBy(() -> service.pay(1L, new StaffOrderRequests.Pay(PaymentMethod.CASH, new BigDecimal("300"), 9L)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("不符");
    }

    @Test
    void payRecordsPayableAmountAndCannotBePaidTwice() {
        operatorExists();
        when(orderRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(order));
        service.pay(1L, new StaffOrderRequests.Pay(PaymentMethod.CASH, new BigDecimal("250"), 9L));
        assertThat(order.getPaidAmount()).isEqualByComparingTo("250");
        assertThat(order.getPaidAt()).isNotNull();
        assertThatThrownBy(() -> service.pay(1L, new StaffOrderRequests.Pay(PaymentMethod.CASH, new BigDecimal("250"), 9L)))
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

        var res = service.create(new StaffOrderRequests.Create("abc-1", null, List.of(2L, 1L, 2L), null, null, 9L));

        assertThat(res.serviceIds()).containsExactly(1L, 2L);
        assertThat(res.serviceName()).isEqualTo("洗車、打蠟");
        assertThat(res.amount()).isEqualByComparingTo("800");

        when(serviceItemRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(new StaffOrderRequests.Create("abc-1", null, List.of(1L, 99L), null, null, 9L)))
                .isInstanceOf(com.carwash.exception.ResourceNotFoundException.class);
    }

    @Test
    void listBetweenResolvesOperatorNames_andValidatesRange() {
        order.setOperatedByEmployeeId(9L);
        LocalDate day = LocalDate.now();
        when(orderRepository.findActiveBetween(day, day)).thenReturn(List.of(order));
        when(employeeRepository.findAllById(List.of(9L)))
                .thenReturn(List.of(com.carwash.entity.Employee.builder().id(9L).name("小王").build()));

        var rows = service.listBetween(day, day);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).operatorName()).isEqualTo("小王");
        assertThat(rows.get(0).serviceName()).isEqualTo("洗車");
        assertThat(rows.get(0).payableAmount()).isEqualByComparingTo("250");

        assertThatThrownBy(() -> service.listBetween(day, day.minusDays(1))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.listBetween(day, day.plusYears(1).plusDays(1))).isInstanceOf(BusinessException.class);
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
        assertThatThrownBy(() -> service.changeStatus(1L, new StaffOrderRequests.ChangeStatus(WalkInOrderStatus.COMPLETED, 9L)))
                .isInstanceOf(BusinessException.class);
        service.changeStatus(1L, new StaffOrderRequests.ChangeStatus(WalkInOrderStatus.IN_PROGRESS, 9L));
        assertThatThrownBy(() -> service.changeStatus(1L, new StaffOrderRequests.ChangeStatus(WalkInOrderStatus.COMPLETED, 9L)))
                .hasMessage("訂單尚未收款，不能完成");
    }

    @Test
    void completedOrderCannotBeDeleted_andDeleteIsSoft() {
        operatorExists();
        when(orderRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(order));
        service.delete(1L, 9L);
        assertThat(order.isDeleted()).isTrue();

        order.setDeleted(false);
        order.setStatus(WalkInOrderStatus.COMPLETED);
        assertThatThrownBy(() -> service.delete(1L, 9L)).hasMessage("已完成的訂單不能修改或刪除");
    }
}
