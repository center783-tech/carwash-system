package com.carwash.service;

import com.carwash.constant.FileConstants;
import com.carwash.constant.PhotoCategory;
import com.carwash.controller.dto.OrderPhotoResponse;
import com.carwash.entity.Employee;
import com.carwash.entity.OrderPhoto;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.OrderPhotoRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.WalkInOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 洗車前照片：每筆線上預約或現場單可上傳車內、車外照片 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPhotoService {

    /** 照片屬於哪一種訂單 */
    public enum OrderType {
        RESERVATION, WALK_IN
    }

    private final OrderPhotoRepository photoRepository;
    private final ReservationRepository reservationRepository;
    private final WalkInOrderRepository walkInOrderRepository;
    private final EmployeeRepository employeeRepository;
    private final FileStorageService fileStorageService;

    @Transactional(readOnly = true)
    public List<OrderPhotoResponse> list(OrderType type, Long orderId) {
        List<OrderPhoto> photos = type == OrderType.RESERVATION
                ? photoRepository.findByReservation(orderId)
                : photoRepository.findByWalkInOrder(orderId);
        return photos.stream().map(OrderPhotoResponse::from).toList();
    }

    @Transactional
    public OrderPhotoResponse upload(OrderType type, Long orderId, PhotoCategory category,
                                     MultipartFile file, Long employeeId) {
        if (category == null) {
            throw new BusinessException("請選擇照片分類（車內／車外）");
        }
        ensureOrderExists(type, orderId);
        long count = type == OrderType.RESERVATION
                ? photoRepository.countByReservationIdAndCategory(orderId, category)
                : photoRepository.countByWalkInOrderIdAndCategory(orderId, category);
        if (count >= FileConstants.MAX_ORDER_PHOTOS_PER_CATEGORY) {
            throw new BusinessException(category.getLabel() + "照片最多 "
                    + FileConstants.MAX_ORDER_PHOTOS_PER_CATEGORY + " 張");
        }
        Employee employee = employeeId == null ? null
                : employeeRepository.findById(employeeId)
                        .orElseThrow(() -> new BusinessException("找不到操作人"));

        String url = fileStorageService.uploadOrderPhoto(file);
        OrderPhoto photo = OrderPhoto.builder()
                .reservationId(type == OrderType.RESERVATION ? orderId : null)
                .walkInOrderId(type == OrderType.WALK_IN ? orderId : null)
                .category(category)
                .url(url)
                .employee(employee)
                .build();
        try {
            return OrderPhotoResponse.from(photoRepository.save(photo));
        } catch (RuntimeException e) {
            // 資料沒存進去就把剛上傳的檔案刪掉，避免留下沒人用的檔案
            deleteFileQuietly(url);
            throw e;
        }
    }

    @Transactional
    public void delete(Long photoId) {
        OrderPhoto photo = photoRepository.findById(photoId)
                .orElseThrow(() -> new ResourceNotFoundException("找不到照片"));
        photoRepository.delete(photo);
        deleteFileQuietly(photo.getUrl());
    }

    private void ensureOrderExists(OrderType type, Long orderId) {
        boolean exists = type == OrderType.RESERVATION
                ? reservationRepository.existsById(orderId)
                : walkInOrderRepository.findByIdAndDeletedFalse(orderId).isPresent();
        if (!exists) {
            throw new ResourceNotFoundException("找不到訂單");
        }
    }

    /** 檔案刪不掉只記錄，資料庫那筆照片已經不在了，不影響畫面 */
    private void deleteFileQuietly(String url) {
        try {
            fileStorageService.delete(url);
        } catch (Exception e) {
            log.warn("刪除洗車前照片檔案失敗，url={}", url, e);
        }
    }
}
