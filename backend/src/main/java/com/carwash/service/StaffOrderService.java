package com.carwash.service;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.WalkInOrderStatus;
import com.carwash.controller.dto.StaffOrderRequests;
import com.carwash.controller.dto.StaffOrderResponse;
import com.carwash.controller.dto.WalkInOrderAdminResponse;
import com.carwash.entity.Employee;
import com.carwash.entity.ServiceItem;
import com.carwash.entity.WalkInOrder;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.repository.WalkInOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 現場操作台：現場訂單的建立、狀態、修改、刪除與收款（現場只收現金）。 */
@Service
@RequiredArgsConstructor
@Transactional
public class StaffOrderService {

    private final WalkInOrderRepository orderRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final EmployeeRepository employeeRepository;

    @Transactional(readOnly = true)
    public List<StaffOrderResponse> listToday() {
        return listByDate(LocalDate.now());
    }

    /** 指定日期未刪除的現場訂單（操作台查歷史訂單用） */
    @Transactional(readOnly = true)
    public List<StaffOrderResponse> listByDate(LocalDate date) {
        return orderRepository.findActiveByDate(date).stream()
                .map(StaffOrderResponse::from).toList();
    }

    /** 後台列表：日期區間（含兩端）內未刪除的現場訂單，區間最多一年 */
    @Transactional(readOnly = true)
    public List<WalkInOrderAdminResponse> listBetween(LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            throw new BusinessException("結束日期不能早於開始日期");
        }
        if (start.plusYears(1).isBefore(end)) {
            throw new BusinessException("查詢區間最多一年");
        }
        List<WalkInOrder> orders = orderRepository.findActiveBetween(start, end);
        Map<Long, String> operators = new HashMap<>();
        employeeRepository.findAllById(orders.stream()
                        .map(WalkInOrder::getOperatedByEmployeeId).filter(Objects::nonNull).distinct().toList())
                .forEach(e -> operators.put(e.getId(), e.getName()));
        return orders.stream()
                .map(o -> WalkInOrderAdminResponse.from(o, operators.get(o.getOperatedByEmployeeId())))
                .toList();
    }

    public StaffOrderResponse create(StaffOrderRequests.Create req) {
        requireOperator(req.operatedByEmployeeId());
        List<ServiceItem> services = findServices(req.serviceIds());
        BigDecimal discount = req.discountAmount() != null ? req.discountAmount() : BigDecimal.ZERO;

        LocalDateTime now = LocalDateTime.now();
        WalkInOrder order = WalkInOrder.builder()
                .plateNumber(normalizePlate(req.plateNumber()))
                .phone(blankToNull(req.phone()))
                .services(services)
                .employee(findEmployee(req.employeeId()))
                .operatedByEmployeeId(req.operatedByEmployeeId())
                .originalAmount(totalOf(services))
                .discountAmount(discount)
                .orderDate(now.toLocalDate())
                .orderTime(now.toLocalTime().withNano(0))
                .build();
        return StaffOrderResponse.from(orderRepository.save(order));
    }

    public StaffOrderResponse update(Long id, StaffOrderRequests.Update req) {
        requireOperator(req.operatedByEmployeeId());
        WalkInOrder order = find(id);
        requireEditable(order);
        List<ServiceItem> services = findServices(req.serviceIds());
        BigDecimal total = totalOf(services);
        if (order.getPaidAt() != null && total.compareTo(order.getOriginalAmount()) != 0) {
            throw new BusinessException("訂單已收款，不能改成不同價格的服務項目");
        }
        order.setPlateNumber(normalizePlate(req.plateNumber()));
        order.setServices(services);
        order.setOriginalAmount(total);
        order.setEmployee(findEmployee(req.employeeId()));
        order.setOperatedByEmployeeId(req.operatedByEmployeeId());
        return StaffOrderResponse.from(order);
    }

    public StaffOrderResponse changeStatus(Long id, StaffOrderRequests.ChangeStatus req) {
        requireOperator(req.operatedByEmployeeId());
        WalkInOrder order = find(id);
        WalkInOrderStatus current = order.getStatus();
        WalkInOrderStatus target = req.status();
        if (target.ordinal() != current.ordinal() + 1) {
            throw new BusinessException("訂單狀態不能從「" + current + "」變更為「" + target + "」");
        }
        if (target == WalkInOrderStatus.COMPLETED && order.getPaidAt() == null) {
            throw new BusinessException("訂單尚未收款，不能完成");
        }
        order.setStatus(target);
        order.setOperatedByEmployeeId(req.operatedByEmployeeId());
        return StaffOrderResponse.from(order);
    }

    public StaffOrderResponse pay(Long id, StaffOrderRequests.Pay req) {
        requireOperator(req.operatedByEmployeeId());
        if (req.method() != PaymentMethod.CASH) {
            throw new BusinessException("現場僅收現金");
        }
        WalkInOrder order = find(id);
        if (order.getPaidAt() != null) {
            throw new BusinessException("訂單已收款");
        }
        if (req.amount().compareTo(order.payable()) != 0) {
            throw new BusinessException("收款金額與應收金額不符，應收 " + order.payable().stripTrailingZeros().toPlainString());
        }
        order.setPaidAmount(order.payable());
        order.setPaymentMethod(PaymentMethod.CASH);
        order.setPaidAt(LocalDateTime.now());
        order.setOperatedByEmployeeId(req.operatedByEmployeeId());
        return StaffOrderResponse.from(order);
    }

    public void delete(Long id, Long operatorId) {
        requireOperator(operatorId);
        WalkInOrder order = find(id);
        requireEditable(order);
        order.setDeleted(true);
        order.setOperatedByEmployeeId(operatorId);
    }

    // ------------------------------------------------------------------

    private WalkInOrder find(Long id) {
        return orderRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> ResourceNotFoundException.of("現場訂單", id));
    }

    private static void requireEditable(WalkInOrder order) {
        if (order.getStatus() == WalkInOrderStatus.COMPLETED) {
            throw new BusinessException("已完成的訂單不能修改或刪除");
        }
    }

    /** 去除重複後依 id 排序，任何一項不存在就整筆拒絕 */
    private List<ServiceItem> findServices(List<Long> ids) {
        return ids.stream().distinct().sorted()
                .map(id -> serviceItemRepository.findById(id)
                        .orElseThrow(() -> ResourceNotFoundException.of("服務項目", id)))
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    private static BigDecimal totalOf(List<ServiceItem> services) {
        return services.stream().map(ServiceItem::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Employee findEmployee(Long id) {
        if (id == null) {
            return null;
        }
        return employeeRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("員工", id));
    }

    private void requireOperator(Long id) {
        if (!employeeRepository.existsById(id)) {
            throw new BusinessException("操作人不存在");
        }
    }

    private static String normalizePlate(String plate) {
        return plate.trim().toUpperCase();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
