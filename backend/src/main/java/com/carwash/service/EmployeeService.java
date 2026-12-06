package com.carwash.service;

import com.carwash.entity.Employee;

import java.util.List;

public interface EmployeeService {

    Employee create(Employee employee);

    Employee update(Long id, String name, String phone, String title);

    /** 啟用 / 停用員工；停用後不會出現在可指派清單、已排的班全部刪除，既有預約不受影響 */
    Employee updateStatus(Long id, Integer status);

    /** 設定現場操作台 PIN 碼；pin 為空白代表清除 */
    Employee updatePin(Long id, String pin);

    /** 驗證 PIN 碼，錯誤或連續錯太多次會丟 BusinessException；未設定 PIN 一律通過 */
    void verifyPin(Long id, String pin);

    Employee assignServices(Long employeeId, List<Long> serviceIds);

    Employee getById(Long id);

    List<Employee> findAvailableByService(Long serviceId);

    /** 多項服務：員工必須每一項都會做 */
    List<Employee> findAvailableByServices(java.util.List<Long> serviceIds);

    /** branchId 為 null 列出全部分店（只有總部會傳 null） */
    List<Employee> findAll(Long branchId);
}
