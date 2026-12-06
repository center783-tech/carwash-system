package com.carwash.service;

import com.carwash.entity.ServiceItem;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface ServiceItemService {

    /** bundleItemIds：組合包含的單項（依顯示順序）；非組合傳 null 或空清單 */
    ServiceItem create(ServiceItem serviceItem, List<Long> bundleItemIds);

    /** 下架時若還有上架中的組合包含此項會擋下；單項時長改變時，包含它的組合時長會跟著重算 */
    ServiceItem update(Long id, ServiceItem updates, List<Long> bundleItemIds);

    void delete(Long id);

    ServiceItem getById(Long id);

    List<ServiceItem> listActive(Long branchId);

    List<ServiceItem> listByCategory(Long branchId, String category);

    /** 後台用：含已下架項目 */
    /** branchId 為 null 列出全部分店（只有總部會傳 null） */
    List<ServiceItem> listAll(Long branchId);

    /**
     * 新分店開張時，把另一間分店的服務項目（含組合內容）整批複製過來，價格之後各店自行調整。
     * 目標分店必須還沒有任何服務項目，避免重複複製；回傳複製的筆數。
     */
    int copyFromBranch(Long sourceBranchId, Long targetBranchId);

    /** 組合包含的單項服務 id；非組合回傳空清單 */
    List<Long> bundleItemIds(ServiceItem item);

    /** 多筆服務的組合單項 id（組合 id → 單項 id），一次查完；非組合不會出現在結果裡 */
    Map<Long, List<Long>> bundleItemIds(Collection<ServiceItem> items);

    /** 各組合內單項目前價格加總（組合 id → 原價），一次查完 */
    Map<Long, BigDecimal> bundleOriginalPrices(Map<Long, List<Long>> itemIdsByBundle);
}
