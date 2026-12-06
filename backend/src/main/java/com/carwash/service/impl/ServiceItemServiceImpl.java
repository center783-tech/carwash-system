package com.carwash.service.impl;

import java.util.Comparator;
import com.carwash.constant.RedisKeyConstants;
import com.carwash.entity.ServiceBundleItem;
import com.carwash.entity.ServiceItem;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.ServiceBundleItemRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.service.ServiceItemService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.function.Supplier;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ServiceItemServiceImpl implements ServiceItemService {

    private final ServiceItemRepository serviceItemRepository;
    private final ServiceBundleItemRepository bundleItemRepository;
    private final RedisTemplate<String, Object> redisTemplate;

    @Override
    public ServiceItem create(ServiceItem serviceItem, List<Long> bundleItemIds) {
        if (serviceItem.getStatus() == null) {
            serviceItem.setStatus(1);
        }
        List<Long> ids = applyBundleRules(serviceItem, null, bundleItemIds);
        ServiceItem saved = serviceItemRepository.save(serviceItem);
        replaceBundleItems(saved.getId(), ids);
        evictListCaches(saved.getBranchId(), saved.getCategory());
        return saved;
    }

    @Override
    public ServiceItem update(Long id, ServiceItem updates, List<Long> bundleItemIds) {
        ServiceItem item = getById(id);
        String oldCategory = item.getCategory();
        Integer oldDuration = item.getDurationMinutes();
        boolean wasActive = isActive(item);

        item.setName(updates.getName());
        item.setDescription(updates.getDescription());
        item.setPrice(updates.getPrice());
        item.setDurationMinutes(updates.getDurationMinutes());
        item.setCategory(updates.getCategory());
        item.setImageUrl(updates.getImageUrl());
        item.setBundle(updates.getBundle());
        if (updates.getStatus() != null) {
            item.setStatus(updates.getStatus());
        }

        List<ServiceItem> parents = serviceItemRepository.findBundlesContaining(id);
        if (wasActive && !isActive(item)) {
            requireNotInActiveBundle(parents);
        }
        if (isBundle(item) && !parents.isEmpty()) {
            throw new BusinessException("此服務已被組合「" + names(parents) + "」包含，不能改成組合");
        }
        List<Long> ids = applyBundleRules(item, id, bundleItemIds);
        ServiceItem saved = serviceItemRepository.save(item);
        replaceBundleItems(id, ids);

        // 分類可能被改掉，新舊分類的快取都要清，不然舊分類頁面還會看到已經不屬於這個分類的項目
        Set<String> categories = new HashSet<>();
        categories.add(oldCategory);
        categories.add(saved.getCategory());
        // 單項時長改了：包含它的組合時長跟著重算（預約時段長度依組合的時長計算）
        if (!isBundle(saved) && !Objects.equals(oldDuration, saved.getDurationMinutes())) {
            for (ServiceItem parent : parents) {
                parent.setDurationMinutes(totalDuration(serviceItemRepository.findAllById(bundleItemIds(parent))));
                serviceItemRepository.save(parent);
                categories.add(parent.getCategory());
            }
        }
        categories.forEach(c -> evictListCaches(saved.getBranchId(), c));
        return saved;
    }

    @Override
    public void delete(Long id) {
        ServiceItem item = getById(id);
        requireNotInActiveBundle(serviceItemRepository.findBundlesContaining(id));
        item.setStatus(0); // 軟刪除，避免已被預約引用的資料被實際刪除
        serviceItemRepository.save(item);
        evictListCaches(item.getBranchId(), item.getCategory());
    }

    @Override
    @Transactional(readOnly = true)
    public ServiceItem getById(Long id) {
        // 單筆查詢讀取頻率低、不是瀏覽頁的效能瓶頸，不快取，資料一定是最新的
        return serviceItemRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("ServiceItem", id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceItem> listActive(Long branchId) {
        return getCachedList(
                RedisKeyConstants.serviceActiveListKey(branchId),
                () -> serviceItemRepository.findByBranchIdAndStatus(branchId, 1)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceItem> listByCategory(Long branchId, String category) {
        return getCachedList(
                RedisKeyConstants.serviceCategoryListKey(branchId, category),
                () -> serviceItemRepository.findByBranchIdAndCategoryAndStatus(branchId, category, 1)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceItem> listAll(Long branchId) {
        return branchId == null ? serviceItemRepository.findAll() : serviceItemRepository.findByBranchId(branchId);
    }

    @Override
    public int copyFromBranch(Long sourceBranchId, Long targetBranchId) {
        if (Objects.equals(sourceBranchId, targetBranchId)) {
            throw new BusinessException("來源與目標分店不能相同");
        }
        if (!serviceItemRepository.findByBranchId(targetBranchId).isEmpty()) {
            throw new BusinessException("目標分店已經有服務項目，不能整批複製");
        }
        List<ServiceItem> sources = serviceItemRepository.findByBranchId(sourceBranchId).stream()
                .sorted(Comparator.comparing(ServiceItem::getId)).toList();
        // 單項先建、組合後建，組合內容才能對應到新分店的單項
        Map<Long, Long> newIds = new HashMap<>();
        for (ServiceItem src : sources) {
            if (!isBundle(src)) {
                newIds.put(src.getId(), serviceItemRepository.save(copyOf(src, targetBranchId)).getId());
            }
        }
        for (ServiceItem src : sources) {
            if (isBundle(src)) {
                ServiceItem saved = serviceItemRepository.save(copyOf(src, targetBranchId));
                List<Long> children = bundleItemRepository.findByBundleIdOrderBySortOrderAsc(src.getId()).stream()
                        .map(b -> newIds.get(b.getItemId())).filter(Objects::nonNull).toList();
                replaceBundleItems(saved.getId(), children);
            }
        }
        sources.stream().map(ServiceItem::getCategory).distinct()
                .forEach(category -> evictListCaches(targetBranchId, category));
        return sources.size();
    }

    private static ServiceItem copyOf(ServiceItem src, Long branchId) {
        return ServiceItem.builder()
                .branchId(branchId)
                .name(src.getName())
                .description(src.getDescription())
                .price(src.getPrice())
                .durationMinutes(src.getDurationMinutes())
                .category(src.getCategory())
                .imageUrl(src.getImageUrl())
                .status(src.getStatus())
                .bundle(src.getBundle())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> bundleItemIds(ServiceItem item) {
        return bundleItemIds(List.of(item)).getOrDefault(item.getId(), List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, List<Long>> bundleItemIds(Collection<ServiceItem> items) {
        List<Long> bundleIds = items.stream().filter(ServiceItemServiceImpl::isBundle).map(ServiceItem::getId).toList();
        if (bundleIds.isEmpty()) {
            return Map.of();
        }
        return bundleItemRepository.findByBundleIdInOrderByBundleIdAscSortOrderAsc(bundleIds).stream()
                .collect(Collectors.groupingBy(ServiceBundleItem::getBundleId, LinkedHashMap::new,
                        Collectors.mapping(ServiceBundleItem::getItemId, Collectors.toList())));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> bundleOriginalPrices(Map<Long, List<Long>> itemIdsByBundle) {
        Set<Long> allItemIds = itemIdsByBundle.values().stream().flatMap(List::stream).collect(Collectors.toSet());
        if (allItemIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, BigDecimal> prices = serviceItemRepository.findAllById(allItemIds).stream()
                .collect(Collectors.toMap(ServiceItem::getId, ServiceItem::getPrice));
        Map<Long, BigDecimal> result = new HashMap<>();
        itemIdsByBundle.forEach((bundleId, itemIds) -> result.put(bundleId, itemIds.stream()
                .map(prices::get).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add)));
        return result;
    }

    /**
     * 組合的規則檢查與整理：至少 2 個單項、不可包含組合或自己、單項需存在；上架中的組合不能包含已下架的單項。
     * 服務時長由各單項加總（預約時段長度依此計算）。回傳整理後（去重、保留順序）的單項 id；非組合回傳空清單。
     */
    private List<Long> applyBundleRules(ServiceItem item, Long selfId, List<Long> requestedIds) {
        if (!isBundle(item)) {
            item.setBundle(0);
            return List.of();
        }
        List<Long> ids = requestedIds == null ? List.of()
                : requestedIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.size() < 2) {
            throw new BusinessException("組合優惠至少要選 2 個服務項目");
        }
        if (selfId != null && ids.contains(selfId)) {
            throw new BusinessException("組合不能包含自己");
        }
        List<ServiceItem> children = serviceItemRepository.findAllById(ids);
        if (children.size() != ids.size()) {
            throw new BusinessException("組合內有不存在的服務項目");
        }
        if (children.stream().anyMatch(c -> !Objects.equals(c.getBranchId(), item.getBranchId()))) {
            throw new BusinessException("組合內不能包含其他分店的服務項目");
        }
        if (children.stream().anyMatch(ServiceItemServiceImpl::isBundle)) {
            throw new BusinessException("組合內不能再包含其他組合");
        }
        List<ServiceItem> inactive = children.stream().filter(c -> !isActive(c)).toList();
        if (isActive(item) && !inactive.isEmpty()) {
            throw new BusinessException("組合內的「" + names(inactive) + "」已下架，請先上架或從組合移除");
        }
        item.setDurationMinutes(totalDuration(children));
        return ids;
    }

    /** 把組合的單項改成 ids（依順序）；只刪掉移除的、新增多的，留下來的只更新順序 */
    private void replaceBundleItems(Long bundleId, List<Long> ids) {
        Map<Long, ServiceBundleItem> existing = bundleItemRepository.findByBundleIdOrderBySortOrderAsc(bundleId).stream()
                .collect(Collectors.toMap(ServiceBundleItem::getItemId, b -> b));
        List<ServiceBundleItem> rows = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            ServiceBundleItem row = existing.remove(ids.get(i));
            if (row == null) {
                row = new ServiceBundleItem(bundleId, ids.get(i), i + 1);
            } else {
                row.setSortOrder(i + 1);
            }
            rows.add(row);
        }
        bundleItemRepository.deleteAll(existing.values());
        bundleItemRepository.saveAll(rows);
    }

    /** 還有上架中的組合包含這個單項時不能下架，否則組合照賣、預約時卻少了一項 */
    private static void requireNotInActiveBundle(List<ServiceItem> parents) {
        List<ServiceItem> active = parents.stream().filter(ServiceItemServiceImpl::isActive).toList();
        if (!active.isEmpty()) {
            throw new BusinessException("組合「" + names(active) + "」還包含這個服務，請先從組合移除或下架組合");
        }
    }

    private static boolean isBundle(ServiceItem item) {
        return Integer.valueOf(1).equals(item.getBundle());
    }

    private static boolean isActive(ServiceItem item) {
        return Integer.valueOf(1).equals(item.getStatus());
    }

    private static int totalDuration(List<ServiceItem> items) {
        return items.stream().mapToInt(ServiceItem::getDurationMinutes).sum();
    }

    private static String names(List<ServiceItem> items) {
        return items.stream().map(ServiceItem::getName).collect(Collectors.joining("」、「"));
    }

    /**
     * 快取讀取共用邏輯：Redis 有資料就直接回傳，沒有的話查資料庫再寫回快取。
     * Redis 連線異常時只記 warning、改查資料庫，不讓快取層的問題影響主要功能（服務項目瀏覽）。
     */
    @SuppressWarnings("unchecked")
    private List<ServiceItem> getCachedList(String key, Supplier<List<ServiceItem>> loader) {
        try {
            Object cached = redisTemplate.opsForValue().get(key);
            if (cached != null) {
                return (List<ServiceItem>) cached;
            }
        } catch (Exception e) {
            log.warn("讀取 Redis 快取失敗，key={}，改查資料庫: {}", key, e.getMessage());
        }

        List<ServiceItem> result = loader.get();

        try {
            redisTemplate.opsForValue().set(key, result, RedisKeyConstants.SERVICE_LIST_TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("寫入 Redis 快取失敗，key={}: {}", key, e.getMessage());
        }

        return result;
    }

    private void evictListCaches(Long branchId, String category) {
        try {
            redisTemplate.delete(RedisKeyConstants.serviceActiveListKey(branchId));
            if (category != null) {
                redisTemplate.delete(RedisKeyConstants.serviceCategoryListKey(branchId, category));
            }
        } catch (Exception e) {
            log.warn("清除 Redis 快取失敗: {}", e.getMessage());
        }
    }
}
