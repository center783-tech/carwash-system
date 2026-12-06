package com.carwash.service.impl;

import com.carwash.entity.Employee;
import com.carwash.entity.ServiceItem;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.EmployeeScheduleRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.service.EmployeeService;
import com.carwash.service.LoginAttemptService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class EmployeeServiceImpl implements EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final com.carwash.repository.ServiceBundleItemRepository bundleItemRepository;
    private final EmployeeScheduleRepository scheduleRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;

    /** PIN 碼錯誤次數與登入共用鎖定規則，以員工 id 計算 */
    private static final String PIN_SCOPE = "employee-pin";

    @Override
    public Employee create(Employee employee) {
        employee.setStatus(1);
        return employeeRepository.save(employee);
    }

    @Override
    public Employee update(Long id, String name, String phone, String title) {
        Employee employee = getById(id);
        employee.setName(name.trim());
        employee.setPhone(phone == null || phone.isBlank() ? null : phone.trim());
        employee.setTitle(title == null || title.isBlank() ? null : title.trim());
        return employeeRepository.save(employee);
    }

    @Override
    public Employee updatePin(Long id, String pin) {
        Employee employee = getById(id);
        employee.setPinHash(pin == null || pin.isBlank() ? null : passwordEncoder.encode(pin));
        loginAttemptService.reset(PIN_SCOPE, String.valueOf(id));
        return employeeRepository.save(employee);
    }

    @Override
    @Transactional(readOnly = true)
    public void verifyPin(Long id, String pin) {
        Employee employee = getById(id);
        if (employee.getPinHash() == null) {
            return;
        }
        String key = String.valueOf(id);
        loginAttemptService.checkNotLocked(PIN_SCOPE, key);
        if (pin == null || !passwordEncoder.matches(pin, employee.getPinHash())) {
            loginAttemptService.recordFailure(PIN_SCOPE, key);
            throw new BusinessException("PIN 碼錯誤");
        }
        loginAttemptService.reset(PIN_SCOPE, key);
    }

    @Override
    public Employee updateStatus(Long id, Integer status) {
        Employee employee = getById(id);
        employee.setStatus(status);
        // 停用 = 離職或暫停，已排的班全部刪除（重新啟用不會恢復，需重新排班）
        if (status == 0) {
            scheduleRepository.deleteByEmployeeId(id);
        }
        return employeeRepository.save(employee);
    }

    @Override
    public Employee assignServices(Long employeeId, List<Long> serviceIds) {
        Employee employee = getById(employeeId);
        Set<ServiceItem> items = new HashSet<>(serviceItemRepository.findAllById(serviceIds));
        if (items.stream().anyMatch(i -> !employee.getBranchId().equals(i.getBranchId()))) {
            throw new BusinessException("不能指派其他分店的服務項目");
        }
        employee.setServiceItems(items);
        return employeeRepository.save(employee);
    }

    @Override
    @Transactional(readOnly = true)
    public Employee getById(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Employee", id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Employee> findAvailableByServices(List<Long> serviceIds) {
        List<Employee> result = null;
        for (Long id : serviceIds.stream().distinct().toList()) {
            List<Employee> capable = findAvailableByService(id);
            if (result == null) {
                result = new java.util.ArrayList<>(capable);
            } else {
                result.retainAll(capable);
            }
        }
        return result == null ? List.of() : result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Employee> findAvailableByService(Long serviceId) {
        ServiceItem item = serviceItemRepository.findById(serviceId).orElse(null);
        if (item != null && Integer.valueOf(1).equals(item.getBundle())) {
            // 組合：員工必須會做組合內的每一項服務（一個查詢算完）
            List<Long> itemIds = bundleItemRepository.findByBundleIdOrderBySortOrderAsc(serviceId).stream()
                    .map(com.carwash.entity.ServiceBundleItem::getItemId).toList();
            return itemIds.isEmpty() ? List.of()
                    : employeeRepository.findAvailableByAllServiceIds(itemIds, itemIds.size());
        }
        return employeeRepository.findAvailableByServiceId(serviceId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Employee> findAll(Long branchId) {
        return branchId == null ? employeeRepository.findAll() : employeeRepository.findByBranchId(branchId);
    }
}
