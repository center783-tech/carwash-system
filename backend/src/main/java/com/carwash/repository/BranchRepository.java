package com.carwash.repository;

import com.carwash.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BranchRepository extends JpaRepository<Branch, Long> {

    Optional<Branch> findByCode(String code);

    boolean existsByCode(String code);

    List<Branch> findByStatusOrderBySortOrderAscIdAsc(Integer status);

    List<Branch> findAllByOrderBySortOrderAscIdAsc();
}
