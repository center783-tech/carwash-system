package com.carwash.service;

import com.carwash.constant.PaymentMethod;
import com.carwash.constant.WalkInOrderStatus;
import com.carwash.controller.dto.StaffAvailabilityResponse;
import com.carwash.controller.dto.StaffOrderRequests;
import com.carwash.controller.dto.StaffOrderResponse;
import com.carwash.controller.dto.WalkInOrderAdminResponse;
import com.carwash.controller.dto.ZoneAvailabilityResponse;
import com.carwash.entity.Employee;
import com.carwash.entity.Member;
import com.carwash.entity.ParkingZone;
import com.carwash.entity.ServiceItem;
import com.carwash.entity.WalkInOrder;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ConfirmRequiredException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.MemberRepository;
import com.carwash.repository.ParkingZoneRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.repository.WalkInOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 現場操作台：現場訂單的建立、狀態、修改、刪除與收款（現場只收現金）。
 * 現場單和線上預約共用停車區名額：開單時扣掉這段時間的預約與還沒完成的現場單，
 * 完成（車開走）就釋放車位。
 */
@Service
@RequiredArgsConstructor
@Transactional
public class StaffOrderService {

    private final WalkInOrderRepository orderRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final EmployeeRepository employeeRepository;
    private final ParkingZoneRepository parkingZoneRepository;
    private final ReservationRepository reservationRepository;
    private final MemberRepository memberRepository;
    private final StaffCustomerService customerService;

    private static final LocalTime LAST_TIME_OF_DAY = LocalTime.of(23, 59, 59);
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    /** 離線暫存的訂單補送時，開單時間最多往回 24 小時 */
    private static final long OFFLINE_MAX_HOURS = 24;

    @Transactional(readOnly = true)
    public List<StaffOrderResponse> listToday(Long branchId) {
        return listByDate(branchId, LocalDate.now());
    }

    /** 指定日期未刪除的現場訂單（操作台查歷史訂單用） */
    @Transactional(readOnly = true)
    public List<StaffOrderResponse> listByDate(Long branchId, LocalDate date) {
        return orderRepository.findActiveByDate(branchId, date).stream()
                .map(StaffOrderResponse::from).toList();
    }

    /** 後台列表：日期區間（含兩端）內未刪除的現場訂單，區間最多一年 */
    @Transactional(readOnly = true)
    /** branchId 為 null 查全部分店（只有總部會傳 null） */
    public List<WalkInOrderAdminResponse> listBetween(Long branchId, LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            throw new BusinessException("結束日期不能早於開始日期");
        }
        if (start.plusYears(1).isBefore(end)) {
            throw new BusinessException("查詢區間最多一年");
        }
        List<WalkInOrder> orders = orderRepository.findActiveBetween(start, end, branchId);
        Map<Long, String> operators = new HashMap<>();
        employeeRepository.findAllById(orders.stream()
                        .map(WalkInOrder::getOperatedByEmployeeId).filter(Objects::nonNull).distinct().toList())
                .forEach(e -> operators.put(e.getId(), e.getName()));
        return orders.stream()
                .map(o -> WalkInOrderAdminResponse.from(o, operators.get(o.getOperatedByEmployeeId())))
                .toList();
    }

    /** 開單前查詢：從現在開始做這些服務，各停車區剩幾個車位、哪些員工這段時間有工作 */
    @Transactional(readOnly = true)
    public StaffAvailabilityResponse availability(Long branchId, List<Long> serviceIds) {
        List<ServiceItem> services = findServices(branchId, serviceIds == null ? List.of() : serviceIds);
        LocalDateTime now = LocalDateTime.now();
        LocalDate date = now.toLocalDate();
        LocalTime start = now.toLocalTime().withNano(0);
        LocalTime end = endOf(start, totalMinutes(services));

        List<ZoneAvailabilityResponse> zones = parkingZoneRepository.findByBranchIdAndStatusOrderByIdAsc(branchId, 1).stream()
                .map(z -> new ZoneAvailabilityResponse(z.getId(), z.getName(), z.getCapacity(),
                        (int) Math.max(z.getCapacity() - usedByWalkIn(z.getId(), date, start, end, -1L), 0)))
                .toList();
        List<Long> busy = employeeRepository.findByBranchIdAndStatus(branchId, 1).stream()
                .map(Employee::getId)
                .filter(id -> employeeBusy(id, date, start, end, -1L))
                .toList();
        return new StaffAvailabilityResponse(start, end, zones, busy);
    }

    /** 用平板單號找已建立的現場單；同一單號同時送達、UNIQUE 擋下第二筆時，controller 用來回傳第一筆 */
    @Transactional(readOnly = true)
    public java.util.Optional<StaffOrderResponse> findByClientRequestId(String clientRequestId) {
        String id = blankToNull(clientRequestId);
        return id == null ? java.util.Optional.empty() : orderRepository.findByClientRequestId(id).map(StaffOrderResponse::from);
    }

    public StaffOrderResponse create(Long branchId, StaffOrderRequests.Create req) {
        // 同一張平板單號重送（例如離線補送、逾時重試）直接回傳原本那張，不重複建單
        String clientRequestId = blankToNull(req.clientRequestId());
        if (clientRequestId != null) {
            var existing = orderRepository.findByClientRequestId(clientRequestId);
            if (existing.isPresent() && !branchId.equals(existing.get().getBranchId())) {
                throw new BusinessException("此單號已在其他分店使用");
            }
            if (existing.isPresent()) {
                return StaffOrderResponse.from(existing.get());
            }
        }

        requireOperator(branchId, req.operatedByEmployeeId());
        List<ServiceItem> services = findServices(branchId, req.serviceIds());
        BigDecimal discount = req.discountAmount() != null ? req.discountAmount() : BigDecimal.ZERO;

        LocalDateTime orderedAt = resolveOrderedAt(req.orderedAt());
        LocalDate date = orderedAt.toLocalDate();
        LocalTime start = orderedAt.toLocalTime().withNano(0);
        LocalTime end = endOf(start, totalMinutes(services));

        List<String> warnings = new ArrayList<>();
        ParkingZone zone = pickZone(branchId, req.zoneId(), date, start, end, -1L, warnings);
        Employee employee = findEmployee(branchId, req.employeeId());
        if (employee != null && employeeBusy(employee.getId(), date, start, end, -1L)) {
            warnings.add(employee.getName() + "在 " + HH_MM.format(end) + " 前已有預約或其他現場單");
        }
        if (!warnings.isEmpty() && !req.forced()) {
            throw new ConfirmRequiredException(String.join("；", warnings) + "。仍要建立嗎？");
        }

        String plate = normalizePlate(req.plateNumber());
        String phone = blankToNull(req.phone());
        WalkInOrder order = WalkInOrder.builder()
                .branchId(branchId)
                .plateNumber(plate)
                .phone(phone)
                .member(resolveMember(branchId, req.memberId(), plate, phone))
                .services(services)
                .employee(employee)
                .zone(zone)
                .operatedByEmployeeId(req.operatedByEmployeeId())
                .originalAmount(totalOf(services))
                .discountAmount(discount)
                .orderDate(date)
                .orderTime(start)
                .estimatedEndTime(end)
                .clientRequestId(clientRequestId)
                .build();
        return StaffOrderResponse.from(orderRepository.save(order));
    }

    public StaffOrderResponse update(Long branchId, Long id, StaffOrderRequests.Update req) {
        requireOperator(branchId, req.operatedByEmployeeId());
        WalkInOrder order = find(branchId, id);
        requireEditable(order);
        List<ServiceItem> services = findServices(branchId, req.serviceIds());
        BigDecimal total = totalOf(services);
        if (order.getPaidAt() != null && total.compareTo(order.getOriginalAmount()) != 0) {
            throw new BusinessException("訂單已收款，不能改成不同價格的服務項目");
        }
        LocalTime end = endOf(order.getOrderTime(), totalMinutes(services));
        Employee employee = findEmployee(branchId, req.employeeId());
        Long currentEmployeeId = order.getEmployee() != null ? order.getEmployee().getId() : null;
        if (employee != null && !employee.getId().equals(currentEmployeeId) && !req.forced()
                && employeeBusy(employee.getId(), order.getOrderDate(), order.getOrderTime(), end, order.getId())) {
            throw new ConfirmRequiredException(employee.getName() + "在 " + HH_MM.format(end)
                    + " 前已有預約或其他現場單。仍要指派嗎？");
        }

        String plate = normalizePlate(req.plateNumber());
        if (!plate.equals(order.getPlateNumber())) {
            // 車牌改了就重新對應會員
            order.setMember(customerService.findMember(branchId, plate, order.getPhone()).orElse(null));
        }
        order.setPlateNumber(plate);
        order.setServices(services);
        order.setOriginalAmount(total);
        order.setEstimatedEndTime(end);
        order.setEmployee(employee);
        order.setOperatedByEmployeeId(req.operatedByEmployeeId());
        return StaffOrderResponse.from(order);
    }

    public StaffOrderResponse changeStatus(Long branchId, Long id, StaffOrderRequests.ChangeStatus req) {
        requireOperator(branchId, req.operatedByEmployeeId());
        WalkInOrder order = find(branchId, id);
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

    public StaffOrderResponse pay(Long branchId, Long id, StaffOrderRequests.Pay req) {
        requireOperator(branchId, req.operatedByEmployeeId());
        if (req.method() != PaymentMethod.CASH) {
            throw new BusinessException("現場僅收現金");
        }
        WalkInOrder order = find(branchId, id);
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

    public void delete(Long branchId, Long id, Long operatorId) {
        requireOperator(branchId, operatorId);
        WalkInOrder order = find(branchId, id);
        requireEditable(order);
        order.setDeleted(true);
        order.setOperatedByEmployeeId(operatorId);
    }

    // ------------------------------------------------------------------

    /**
     * 決定現場單要佔哪個停車區：
     * 有指定就用指定的；沒指定就依序找還有空位的區。
     * 都滿了加一筆警告（現場確認後仍可建立，此時挑最不擠的區）；完全沒有啟用的停車區則不佔名額。
     */
    private ParkingZone pickZone(Long branchId, Long zoneId, LocalDate date, LocalTime start, LocalTime end,
                                 Long excludeId, List<String> warnings) {
        if (zoneId != null) {
            ParkingZone zone = parkingZoneRepository.findByIdForUpdate(zoneId)
                    .filter(z -> branchId.equals(z.getBranchId()))
                    .orElseThrow(() -> ResourceNotFoundException.of("停車區", zoneId));
            if (zone.getStatus() == null || zone.getStatus() != 1) {
                throw new BusinessException("此停車區目前未啟用");
            }
            long used = usedByWalkIn(zone.getId(), date, start, end, excludeId);
            if (used >= zone.getCapacity()) {
                warnings.add(zone.getName() + "在 " + HH_MM.format(end) + " 前已滿（" + used + "/" + zone.getCapacity()
                        + "，含線上預約）");
            }
            return zone;
        }

        List<ParkingZone> zones = parkingZoneRepository.findByBranchIdAndStatusOrderByIdAsc(branchId, 1);
        if (zones.isEmpty()) {
            return null;
        }
        ParkingZone leastBusy = null;
        long leastFree = Long.MIN_VALUE;
        for (ParkingZone z : zones) {
            // 先鎖住再算，避免和同時進來的線上預約或另一台平板搶到同一個車位
            ParkingZone locked = parkingZoneRepository.findByIdForUpdate(z.getId()).orElse(z);
            long free = locked.getCapacity() - usedByWalkIn(locked.getId(), date, start, end, excludeId);
            if (free > 0) {
                return locked;
            }
            if (free > leastFree) {
                leastFree = free;
                leastBusy = locked;
            }
        }
        warnings.add("所有停車區在 " + HH_MM.format(end) + " 前都已滿（含線上預約）");
        return leastBusy;
    }

    /** 現場開單時某停車區已用車位 = 時段重疊、還沒完成的線上預約 + 還沒完成的現場單 */
    private long usedByWalkIn(Long zoneId, LocalDate date, LocalTime start, LocalTime end, Long excludeId) {
        return reservationRepository.countActiveOverlapping(zoneId, date, start, end)
                + orderRepository.countOccupyingZone(zoneId, date, end, excludeId);
    }

    private boolean employeeBusy(Long employeeId, LocalDate date, LocalTime start, LocalTime end, Long excludeId) {
        return reservationRepository.countEmployeeActiveOverlapping(employeeId, date, start, end) > 0
                || orderRepository.countEmployeeOccupying(employeeId, date, end, excludeId) > 0;
    }

    /** 平板有指定會員就用指定的，否則依車牌／電話自動對應（對不到就是 null） */
    private Member resolveMember(Long branchId, Long memberId, String plate, String phone) {
        if (memberId != null) {
            return memberRepository.findById(memberId)
                    .filter(m -> branchId.equals(m.getBranchId()))
                    .orElseThrow(() -> ResourceNotFoundException.of("會員", memberId));
        }
        return customerService.findMember(branchId, plate, phone).orElse(null);
    }

    /** 一般開單用現在時間；離線暫存補送時用平板記錄的開單時間（不能是未來，也不能超過 24 小時前） */
    private static LocalDateTime resolveOrderedAt(LocalDateTime orderedAt) {
        LocalDateTime now = LocalDateTime.now();
        if (orderedAt == null) {
            return now;
        }
        if (orderedAt.isAfter(now.plusMinutes(5)) || orderedAt.isBefore(now.minusHours(OFFLINE_MAX_HOURS))) {
            throw new BusinessException("開單時間不正確（只接受 24 小時內）");
        }
        return orderedAt.isAfter(now) ? now : orderedAt;
    }

    private static int totalMinutes(List<ServiceItem> services) {
        return services.stream()
                .map(ServiceItem::getDurationMinutes)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
    }

    /** 預估完成時間；至少 1 分鐘，跨過午夜就停在 23:59:59 */
    public static LocalTime endOf(LocalTime start, int minutes) {
        int m = Math.max(minutes, 1);
        LocalTime end = start.plusMinutes(m);
        if (m >= 24 * 60 || !end.isAfter(start)) {
            return LAST_TIME_OF_DAY;
        }
        return end;
    }

    private WalkInOrder find(Long branchId, Long id) {
        return orderRepository.findByIdAndDeletedFalse(id)
                .filter(o -> branchId.equals(o.getBranchId()))
                .orElseThrow(() -> ResourceNotFoundException.of("現場訂單", id));
    }

    private static void requireEditable(WalkInOrder order) {
        if (order.getStatus() == WalkInOrderStatus.COMPLETED) {
            throw new BusinessException("已完成的訂單不能修改或刪除");
        }
    }

    /** 去除重複後依 id 排序，任何一項不存在就整筆拒絕 */
    private List<ServiceItem> findServices(Long branchId, List<Long> ids) {
        return ids.stream().distinct().sorted()
                .map(id -> serviceItemRepository.findById(id)
                        .filter(s -> branchId.equals(s.getBranchId()))
                        .orElseThrow(() -> ResourceNotFoundException.of("服務項目", id)))
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    private static BigDecimal totalOf(List<ServiceItem> services) {
        return services.stream().map(ServiceItem::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Employee findEmployee(Long branchId, Long id) {
        if (id == null) {
            return null;
        }
        return employeeRepository.findById(id)
                .filter(e -> branchId.equals(e.getBranchId()))
                .orElseThrow(() -> ResourceNotFoundException.of("員工", id));
    }

    private void requireOperator(Long branchId, Long id) {
        if (!employeeRepository.existsByIdAndBranchId(id, branchId)) {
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
