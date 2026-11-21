package com.carwash.controller;

import com.carwash.controller.dto.ServiceItemRequest;
import com.carwash.controller.dto.ServiceItemResponse;
import com.carwash.entity.ServiceItem;
import com.carwash.response.ApiResponse;
import com.carwash.service.ServiceItemService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Tag(name = "服務項目", description = "洗車/美容/保養服務項目的瀏覽與後台維護")
@RestController
@RequestMapping("/api/services")
@RequiredArgsConstructor
public class ServiceItemController {

    private final ServiceItemService serviceItemService;

    @PostMapping
    public ApiResponse<ServiceItemResponse> create(@Valid @RequestBody ServiceItemRequest req) {
        ServiceItem item = toEntity(req);
        return ApiResponse.success("新增服務項目成功", toResponse(serviceItemService.create(item, req.getBundleItemIds())));
    }

    @GetMapping
    public ApiResponse<List<ServiceItemResponse>> list(@RequestParam(required = false) String category) {
        List<ServiceItem> items = (category != null)
                ? serviceItemService.listByCategory(category)
                : serviceItemService.listActive();
        return ApiResponse.success(toResponses(items));
    }

    @GetMapping("/admin/all")
    public ApiResponse<List<ServiceItemResponse>> listAllForAdmin() {
        return ApiResponse.success(toResponses(serviceItemService.listAll()));
    }

    @GetMapping("/{id}")
    public ApiResponse<ServiceItemResponse> getById(@PathVariable Long id) {
        return ApiResponse.success(toResponse(serviceItemService.getById(id)));
    }

    @PutMapping("/{id}")
    public ApiResponse<ServiceItemResponse> update(@PathVariable Long id, @Valid @RequestBody ServiceItemRequest req) {
        ServiceItem updates = toEntity(req);
        return ApiResponse.success("更新成功", toResponse(serviceItemService.update(id, updates, req.getBundleItemIds())));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        serviceItemService.delete(id);
        return ApiResponse.success("下架成功", null);
    }

    private ServiceItem toEntity(ServiceItemRequest req) {
        return ServiceItem.builder()
                .name(req.getName())
                .description(req.getDescription())
                .price(req.getPrice())
                .durationMinutes(req.getDurationMinutes())
                .category(req.getCategory())
                .imageUrl(req.getImageUrl())
                .status(req.getStatus())
                .bundle(Boolean.TRUE.equals(req.getBundle()) ? 1 : 0)
                .build();
    }

    private ServiceItemResponse toResponse(ServiceItem item) {
        return toResponses(List.of(item)).get(0);
    }

    /** 組合的單項與原價一次查完（2 個查詢），不是每個組合各查一次 */
    private List<ServiceItemResponse> toResponses(List<ServiceItem> items) {
        Map<Long, List<Long>> itemIds = serviceItemService.bundleItemIds(items);
        Map<Long, BigDecimal> originalPrices = serviceItemService.bundleOriginalPrices(itemIds);
        return items.stream()
                .map(item -> ServiceItemResponse.from(item,
                        itemIds.getOrDefault(item.getId(), List.of()), originalPrices.get(item.getId())))
                .collect(Collectors.toList());
    }
}
