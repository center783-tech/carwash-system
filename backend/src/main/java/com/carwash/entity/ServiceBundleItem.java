package com.carwash.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/** 組合優惠包含的單項服務（service_bundle_items，見 V038）；一列一個單項 */
@Entity
@Table(name = "service_bundle_items")
@IdClass(ServiceBundleItem.Key.class)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ServiceBundleItem {

    /** 組合的服務 id */
    @Id
    @Column(name = "bundle_id")
    private Long bundleId;

    /** 組合內單項的服務 id */
    @Id
    @Column(name = "item_id")
    private Long itemId;

    /** 顯示順序，從 1 開始 */
    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long bundleId;
        private Long itemId;
    }
}
