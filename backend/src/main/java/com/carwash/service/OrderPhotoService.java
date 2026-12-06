package com.carwash.service;

import com.carwash.constant.FileConstants;
import com.carwash.constant.PhotoCategory;
import com.carwash.controller.dto.MemberOrderPhotosResponse;
import com.carwash.controller.dto.OrderMessageResponse;
import com.carwash.controller.dto.OrderPhotoResponse;
import com.carwash.entity.Employee;
import com.carwash.entity.OrderMessage;
import com.carwash.entity.OrderPhoto;
import com.carwash.entity.Reservation;
import com.carwash.entity.WalkInOrder;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.OrderMessageRepository;
import com.carwash.repository.OrderPhotoRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.WalkInOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 洗車前照片：每筆線上預約或現場單可上傳車內、車外照片，並可留一則留言給會員 */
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
    private final OrderMessageRepository messageRepository;
    private final ReservationMailNotifier mailNotifier;

    private static final DateTimeFormatter ORDER_TIME = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm");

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

    @Transactional(readOnly = true)
    public OrderMessageResponse getMessage(OrderType type, Long orderId) {
        return OrderMessageResponse.from(findMessage(type, orderId));
    }

    /** 儲存店家留言；空白代表刪除。內容有變更時寄 Email 通知會員（有對應會員且有 Email 才寄） */
    @Transactional
    public OrderMessageResponse saveMessage(OrderType type, Long orderId, String message) {
        String text = message == null ? "" : message.strip();
        if (text.length() > 500) {
            throw new BusinessException("留言最多 500 字");
        }
        Reservation reservation = null;
        WalkInOrder walkIn = null;
        if (type == OrderType.RESERVATION) {
            reservation = reservationRepository.findById(orderId)
                    .orElseThrow(() -> new ResourceNotFoundException("找不到訂單"));
        } else {
            walkIn = walkInOrderRepository.findByIdAndDeletedFalse(orderId)
                    .orElseThrow(() -> new ResourceNotFoundException("找不到訂單"));
        }

        OrderMessage existing = findMessage(type, orderId);
        if (text.isEmpty()) {
            if (existing != null) {
                messageRepository.delete(existing);
            }
            return OrderMessageResponse.EMPTY;
        }
        if (existing != null && existing.getMessage().equals(text)) {
            return OrderMessageResponse.from(existing);
        }
        OrderMessage saved = existing != null ? existing : OrderMessage.builder()
                .reservationId(type == OrderType.RESERVATION ? orderId : null)
                .walkInOrderId(type == OrderType.WALK_IN ? orderId : null)
                .build();
        saved.setMessage(text);
        saved = messageRepository.saveAndFlush(saved);

        if (reservation != null) {
            String when = reservation.getReservationDate().atTime(reservation.getTimeSlotStart()).format(ORDER_TIME);
            mailNotifier.orderMessage(reservation.getMember(), when + " 的洗車預約", text, true);
        } else {
            String when = walkIn.getOrderDate() != null && walkIn.getOrderTime() != null
                    ? walkIn.getOrderDate().atTime(walkIn.getOrderTime()).format(ORDER_TIME) + " " : "";
            mailNotifier.orderMessage(walkIn.getMember(),
                    when + "的現場洗車（車牌 " + walkIn.getPlateNumber() + "）", text, false);
        }
        return OrderMessageResponse.from(saved);
    }

    /** 會員查看自己預約的照片與留言；權限由 controller 檢查 */
    @Transactional(readOnly = true)
    public MemberOrderPhotosResponse memberView(Long reservationId) {
        return new MemberOrderPhotosResponse(
                getMessage(OrderType.RESERVATION, reservationId),
                list(OrderType.RESERVATION, reservationId));
    }

    /** 我的預約列表用：一次查出這些預約的留言內容 */
    @Transactional(readOnly = true)
    public Map<Long, String> messagesOfReservations(Collection<Long> reservationIds) {
        if (reservationIds.isEmpty()) {
            return Map.of();
        }
        return messageRepository.findByReservationIdIn(reservationIds).stream()
                .collect(Collectors.toMap(OrderMessage::getReservationId, OrderMessage::getMessage));
    }

    /** 我的預約列表用：這些預約裡有上傳照片的 id */
    @Transactional(readOnly = true)
    public Set<Long> reservationsWithPhotos(Collection<Long> reservationIds) {
        if (reservationIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(photoRepository.findReservationIdsWithPhotos(reservationIds));
    }

    private OrderMessage findMessage(OrderType type, Long orderId) {
        return (type == OrderType.RESERVATION
                ? messageRepository.findByReservationId(orderId)
                : messageRepository.findByWalkInOrderId(orderId)).orElse(null);
    }

    /** 訂單所屬分店；後台照片相關 API 用來檢查店長只能操作自己分店的訂單 */
    @Transactional(readOnly = true)
    public Long branchOf(OrderType type, Long orderId) {
        if (type == OrderType.RESERVATION) {
            return reservationRepository.findById(orderId)
                    .orElseThrow(() -> new ResourceNotFoundException("找不到訂單")).getBranchId();
        }
        return walkInOrderRepository.findByIdAndDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("找不到訂單")).getBranchId();
    }

    @Transactional(readOnly = true)
    public Long branchOfPhoto(Long photoId) {
        OrderPhoto photo = photoRepository.findById(photoId)
                .orElseThrow(() -> new ResourceNotFoundException("找不到照片"));
        return photo.getReservationId() != null
                ? branchOf(OrderType.RESERVATION, photo.getReservationId())
                : branchOf(OrderType.WALK_IN, photo.getWalkInOrderId());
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
