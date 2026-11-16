package com.carwash.controller;

import com.carwash.constant.PhotoCategory;
import com.carwash.controller.dto.OrderPhotoResponse;
import com.carwash.response.ApiResponse;
import com.carwash.service.OrderPhotoService;
import com.carwash.service.OrderPhotoService.OrderType;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "洗車前照片", description = "線上預約／現場單的車內、車外照片（僅限 ADMIN / STAFF，見 SecurityConfig）")
@RestController
@RequestMapping("/api/staff/photos")
@RequiredArgsConstructor
public class OrderPhotoController {

    private final OrderPhotoService photoService;

    @GetMapping("/reservations/{id}")
    public ApiResponse<List<OrderPhotoResponse>> listForReservation(@PathVariable Long id) {
        return ApiResponse.success(photoService.list(OrderType.RESERVATION, id));
    }

    @GetMapping("/walk-in-orders/{id}")
    public ApiResponse<List<OrderPhotoResponse>> listForWalkInOrder(@PathVariable Long id) {
        return ApiResponse.success(photoService.list(OrderType.WALK_IN, id));
    }

    /** operatedByEmployeeId：平板的操作人，後台網頁上傳不帶 */
    @PostMapping("/reservations/{id}")
    public ApiResponse<OrderPhotoResponse> uploadForReservation(
            @PathVariable Long id,
            @RequestParam PhotoCategory category,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) Long operatedByEmployeeId) {
        return ApiResponse.success("上傳成功",
                photoService.upload(OrderType.RESERVATION, id, category, file, operatedByEmployeeId));
    }

    @PostMapping("/walk-in-orders/{id}")
    public ApiResponse<OrderPhotoResponse> uploadForWalkInOrder(
            @PathVariable Long id,
            @RequestParam PhotoCategory category,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) Long operatedByEmployeeId) {
        return ApiResponse.success("上傳成功",
                photoService.upload(OrderType.WALK_IN, id, category, file, operatedByEmployeeId));
    }

    @DeleteMapping("/{photoId}")
    public ApiResponse<Void> delete(@PathVariable Long photoId) {
        photoService.delete(photoId);
        return ApiResponse.success("照片已刪除", null);
    }
}
