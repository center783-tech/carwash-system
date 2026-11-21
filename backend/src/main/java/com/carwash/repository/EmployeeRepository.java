package com.carwash.repository;

import com.carwash.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    List<Employee> findByStatus(Integer status);

    /** 建立預約指定員工時先鎖住，避免兩筆預約同時排到同一位員工的重疊時段 */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Employee e WHERE e.id = :id")
    java.util.Optional<Employee> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT e FROM Employee e JOIN e.serviceItems s WHERE s.id = :serviceId AND e.status = 1")
    List<Employee> findAvailableByServiceId(@Param("serviceId") Long serviceId);
}
