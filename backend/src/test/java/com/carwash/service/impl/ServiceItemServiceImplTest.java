package com.carwash.service.impl;

import com.carwash.entity.ServiceBundleItem;
import com.carwash.entity.ServiceItem;
import com.carwash.exception.BusinessException;
import com.carwash.repository.ServiceBundleItemRepository;
import com.carwash.repository.ServiceItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 組合優惠（service_bundle_items）的規則：擋下架、時長連動、單項順序 */
@ExtendWith(MockitoExtension.class)
class ServiceItemServiceImplTest {

    @Mock private ServiceItemRepository serviceItemRepository;
    @Mock private ServiceBundleItemRepository bundleItemRepository;
    @Mock private RedisTemplate<String, Object> redisTemplate;

    @InjectMocks
    private ServiceItemServiceImpl service;

    private ServiceItem wash;    // 單項 1：洗車 30 分
    private ServiceItem wax;     // 單項 2：打蠟 60 分
    private ServiceItem combo;   // 組合 10：洗車＋打蠟

    @BeforeEach
    void setUp() {
        wash = single(1L, "洗車", 30, "300");
        wax = single(2L, "打蠟", 60, "500");
        combo = ServiceItem.builder().id(10L).name("洗車打蠟組").price(new BigDecimal("700"))
                .durationMinutes(90).category("洗車").bundle(1).status(1).build();
        lenient().when(serviceItemRepository.save(any(ServiceItem.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static ServiceItem single(Long id, String name, int minutes, String price) {
        return ServiceItem.builder().id(id).name(name).durationMinutes(minutes).price(new BigDecimal(price))
                .category("洗車").bundle(0).status(1).build();
    }

    private static ServiceItem copyWithStatus(ServiceItem src, int status) {
        return ServiceItem.builder().name(src.getName()).price(src.getPrice()).durationMinutes(src.getDurationMinutes())
                .category(src.getCategory()).bundle(src.getBundle()).status(status).build();
    }

    @Test
    void delete_itemInActiveBundle_blocked() {
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash));
        when(serviceItemRepository.findBundlesContaining(1L)).thenReturn(List.of(combo));

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("洗車打蠟組");
        assertThat(wash.getStatus()).isEqualTo(1);
        verify(serviceItemRepository, never()).save(any());
    }

    @Test
    void update_deactivateItemInActiveBundle_blocked() {
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash));
        when(serviceItemRepository.findBundlesContaining(1L)).thenReturn(List.of(combo));

        assertThatThrownBy(() -> service.update(1L, copyWithStatus(wash, 0), null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("請先從組合移除或下架組合");
        verify(serviceItemRepository, never()).save(any());
    }

    @Test
    void update_deactivateItemInInactiveBundle_allowed() {
        combo.setStatus(0);
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash));
        when(serviceItemRepository.findBundlesContaining(1L)).thenReturn(List.of(combo));

        ServiceItem saved = service.update(1L, copyWithStatus(wash, 0), null);

        assertThat(saved.getStatus()).isZero();
    }

    @Test
    void update_itemDurationChanged_recalculatesBundleDuration() {
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash));
        when(serviceItemRepository.findBundlesContaining(1L)).thenReturn(List.of(combo));
        when(bundleItemRepository.findByBundleIdInOrderByBundleIdAscSortOrderAsc(List.of(10L)))
                .thenReturn(List.of(new ServiceBundleItem(10L, 1L, 1), new ServiceBundleItem(10L, 2L, 2)));
        when(serviceItemRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(wash, wax));

        ServiceItem updates = copyWithStatus(wash, 1);
        updates.setDurationMinutes(45);
        service.update(1L, updates, null);

        assertThat(combo.getDurationMinutes()).isEqualTo(105); // 45 + 60
        verify(serviceItemRepository).save(combo);
    }

    @Test
    void create_bundle_savesItemsInOrderAndSumsDuration() {
        when(serviceItemRepository.findAllById(List.of(2L, 1L))).thenReturn(List.of(wax, wash));
        when(serviceItemRepository.save(any(ServiceItem.class))).thenAnswer(inv -> {
            ServiceItem s = inv.getArgument(0);
            s.setId(11L);
            return s;
        });
        ServiceItem newCombo = ServiceItem.builder().name("新組合").price(new BigDecimal("700"))
                .durationMinutes(1).category("洗車").bundle(1).build();

        service.create(newCombo, List.of(2L, 1L, 2L));

        assertThat(newCombo.getDurationMinutes()).isEqualTo(90);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ServiceBundleItem>> rows = ArgumentCaptor.forClass(List.class);
        verify(bundleItemRepository).saveAll(rows.capture());
        assertThat(rows.getValue()).containsExactly(
                new ServiceBundleItem(11L, 2L, 1), new ServiceBundleItem(11L, 1L, 2));
    }

    @Test
    void create_activeBundleWithInactiveItem_blocked() {
        wax.setStatus(0);
        when(serviceItemRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(wash, wax));
        ServiceItem newCombo = ServiceItem.builder().name("新組合").price(new BigDecimal("700"))
                .durationMinutes(1).bundle(1).status(1).build();

        assertThatThrownBy(() -> service.create(newCombo, List.of(1L, 2L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("「打蠟」已下架");
        verify(serviceItemRepository, never()).save(any());
    }

    @Test
    void update_itemContainedInBundle_cannotBecomeBundle() {
        when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(wash));
        when(serviceItemRepository.findBundlesContaining(1L)).thenReturn(List.of(combo));
        ServiceItem updates = copyWithStatus(wash, 1);
        updates.setBundle(1);

        assertThatThrownBy(() -> service.update(1L, updates, List.of(2L, 3L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不能改成組合");
    }

    @Test
    void update_bundleItems_onlyRemovesDroppedRows() {
        ServiceItem rinse = single(3L, "內裝", 40, "400");
        when(serviceItemRepository.findById(10L)).thenReturn(Optional.of(combo));
        when(serviceItemRepository.findBundlesContaining(10L)).thenReturn(List.of());
        when(serviceItemRepository.findAllById(List.of(1L, 3L))).thenReturn(List.of(wash, rinse));
        ServiceBundleItem keep = new ServiceBundleItem(10L, 1L, 1);
        ServiceBundleItem drop = new ServiceBundleItem(10L, 2L, 2);
        when(bundleItemRepository.findByBundleIdOrderBySortOrderAsc(10L)).thenReturn(List.of(keep, drop));

        ServiceItem updates = copyWithStatus(combo, 1);
        service.update(10L, updates, List.of(1L, 3L));

        verify(bundleItemRepository).deleteAll(argThat(rows -> {
            List<ServiceBundleItem> list = new java.util.ArrayList<>();
            rows.forEach(list::add);
            return list.equals(List.of(drop));
        }));
        assertThat(combo.getDurationMinutes()).isEqualTo(70); // 30 + 40
    }

    @Test
    void bundleOriginalPrices_sumsCurrentPricesInOneQuery() {
        when(serviceItemRepository.findAllById(any())).thenReturn(List.of(wash, wax));

        Map<Long, BigDecimal> prices = service.bundleOriginalPrices(Map.of(10L, List.of(1L, 2L)));

        assertThat(prices.get(10L)).isEqualByComparingTo("800");
        verify(serviceItemRepository, times(1)).findAllById(any());
    }
}
