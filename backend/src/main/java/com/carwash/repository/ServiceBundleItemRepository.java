package com.carwash.repository;

import com.carwash.entity.ServiceBundleItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ServiceBundleItemRepository extends JpaRepository<ServiceBundleItem, ServiceBundleItem.Key> {

    List<ServiceBundleItem> findByBundleIdOrderBySortOrderAsc(Long bundleId);

    /** 服務列表一次撈出所有組合的單項，不用每個組合各查一次 */
    List<ServiceBundleItem> findByBundleIdInOrderByBundleIdAscSortOrderAsc(Collection<Long> bundleIds);
}
