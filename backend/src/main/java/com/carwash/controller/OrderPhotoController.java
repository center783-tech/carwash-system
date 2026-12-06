package com.carwash.controller;

import com.carwash.constant.PhotoCategory;
import com.carwash.controller.dto.OrderMessageRequest;
import com.carwash.controller.dto.OrderMessageResponse;
import com.carwash.controller.dto.OrderPhotoResponse;
import com.carwash.response.ApiResponse;
import com.carwash.service.OrderPhotoService;
import com.carwash.service.OrderPhotoService.OrderType;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.carwash.security.AccessGuard;
import com.carwash.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
    public ApiResponse<List<OrderPhotoResponse>> listForReservation(@PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, photoService.branchOf(OrderType.RESERVATION, id));
        return ApiResponse.success(photoService.list(OrderType.RESERVATION, id));
    }

    @GetMapping("/walk-in-orders/{id}")
    public ApiResponse<List<OrderPhotoResponse>> listForWalkInOrder(@PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, photoService.branchOf(OrderType.WALK_IN, id));
        return ApiResponse.success(photoService.list(OrderType.WALK_IN, id));
    }

    /** operatedByEmployeeId：平板的操作人，後台網頁上傳不帶 */
    @PostMapping("/reservations/{id}")
    public ApiResponse<OrderPhotoResponse> uploadForReservation(
            @PathVariable Long id,
            @RequestParam PhotoCategory category,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) Long operatedByEmployeeId,
            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, photoService.branchOf(OrderType.RESERVATION, id));
        return ApiResponse.success("上傳成功",
                photoService.upload(OrderType.RESERVATION, id, category, file, operatedByEmployeeId));
    }

    @PostMapping("/walk-in-orders/{id}")
    public ApiResponse<OrderPhotoResponse> uploadForWalkInOrder(
            @PathVariable Long id,
            @RequestParam PhotoCategory category,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) Long operatedByEmployeeId,
            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, photoService.branchOf(OrderType.WALK_IN, id));
        return ApiResponse.success("上傳成功",
                photoService.upload(OrderType.WALK_IN, id, category, file, operatedByEmployeeId));
    }

    /** 給會員的留言：每筆訂單一則，PUT 覆蓋，空白代表刪除 */
    @GetMapping("/reservations/{id}/message")
    public ApiResponse<OrderMessageResponse> getReservationMessage(@PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, photoService.branchOf(OrderType.RESERVATION, id));
        return ApiResponse.success(photoService.getMessage(OrderType.RESERVATION, id));
    }

    @PutMapping("/reservations/{id}/message")
    public ApiResponse<OrderMessageResponse> saveReservationMessage(@PathVariable Long id,
                                                                    @Valid @RequestBody OrderMessageRequest req,
            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, photoService.branchOf(OrderType.RESERVATION, id));
        return ApiResponse.success("留言已儲存",
                photoService.saveMessage(OrderType.RESERVATION, id, req.getMessage()));
    }

    @GetMapping("/walk-in-orders/{id}/message")
    public ApiResponse<OrderMessageResponse> getWalkInOrderMessage(@PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, photoService.branchOf(OrderType.WALK_IN, id));
        return ApiResponse.success(photoService.getMessage(OrderType.WALK_IN, id));
    }

    @PutMapping("/walk-in-orders/{id}/message")
    public ApiResponse<OrderMessageResponse> saveWalkInOrderMessage(@PathVariable Long id,
                                                                    @Valid @RequestBody OrderMessageRequest req,
            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, photoService.branchOf(OrderType.WALK_IN, id));
        return ApiResponse.success("留言已儲存",
                photoService.saveMessage(OrderType.WALK_IN, id, req.getMessage()));
    }

    @DeleteMapping("/{photoId}")
    public ApiResponse<Void> delete(@PathVariable Long photoId,
            @AuthenticationPrincipal UserPrincipal principal) {
        AccessGuard.requireBranch(principal, photoService.branchOfPhoto(photoId));
        photoService.delete(photoId);
        return ApiResponse.success("照片已刪除", null);
    }
}
