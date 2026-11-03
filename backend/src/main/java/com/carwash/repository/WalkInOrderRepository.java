package com.carwash.repository;

import com.carwash.entity.WalkInOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WalkInOrderRepository extends JpaRepository<WalkInOrder, Long> {

    @Query("select distinct o from WalkInOrder o left join fetch o.services left join fetch o.employee "
            + "where o.orderDate = :date and o.deleted = false order by o.orderTime")
    List<WalkInOrder> findActiveByDate(@Param("date") LocalDate date);

    /** 日期落在 [from, to]（含兩端）、未刪除的現場訂單，新的在前（後台列表用） */
    @Query("select distinct o from WalkInOrder o left join fetch o.services left join fetch o.employee "
            + "where o.orderDate >= :from and o.orderDate <= :to and o.deleted = false "
            + "order by o.orderDate desc, o.orderTime desc, o.id desc")
    List<WalkInOrder> findActiveBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    Optional<WalkInOrder> findByIdAndDeletedFalse(Long id);

    /** 已收款、未刪除、日期落在 [from, to) 的現場訂單（報表用） */
    @Query("select distinct o from WalkInOrder o left join fetch o.services "
            + "where o.deleted = false and o.paidAt is not null and o.orderDate >= :from and o.orderDate < :to")
    List<WalkInOrder> findPaidBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
