package com.carwash.repository;

import com.carwash.entity.ServiceItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ServiceItemRepository extends JpaRepository<ServiceItem, Long> {

    List<ServiceItem> findByBranchIdAndStatus(Long branchId, Integer status);

    List<ServiceItem> findByBranchId(Long branchId);

    List<ServiceItem> findByCategory(String category);

    List<ServiceItem> findByBranchIdAndCategoryAndStatus(Long branchId, String category, Integer status);

    /** 包含這個單項的所有組合（改單項時長、下架單項時用） */
    @org.springframework.data.jpa.repository.Query("select b from ServiceItem b where b.id in "
            + "(select bi.bundleId from ServiceBundleItem bi where bi.itemId = :itemId) order by b.id")
    List<ServiceItem> findBundlesContaining(@org.springframework.data.repository.query.Param("itemId") Long itemId);
}
