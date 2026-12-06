package com.carwash.repository;

import com.carwash.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    List<Employee> findByStatus(Integer status);

    List<Employee> findByBranchId(Long branchId);

    boolean existsByIdAndBranchId(Long id, Long branchId);

    List<Employee> findByBranchIdAndStatus(Long branchId, Integer status);

    /** 建立預約指定員工時先鎖住，避免兩筆預約同時排到同一位員工的重疊時段 */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Employee e WHERE e.id = :id")
    java.util.Optional<Employee> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT e FROM Employee e JOIN e.serviceItems s WHERE s.id = :serviceId AND e.status = 1")
    List<Employee> findAvailableByServiceId(@Param("serviceId") Long serviceId);

    /** 在職、而且這些服務每一項都會做的員工（組合優惠用；serviceIds 不可重複） */
    @Query("SELECT e FROM Employee e WHERE e.status = 1 AND "
            + "(SELECT COUNT(s) FROM Employee e2 JOIN e2.serviceItems s WHERE e2.id = e.id AND s.id IN :serviceIds) = :count")
    List<Employee> findAvailableByAllServiceIds(@Param("serviceIds") java.util.Collection<Long> serviceIds,
                                                @Param("count") long count);
}
