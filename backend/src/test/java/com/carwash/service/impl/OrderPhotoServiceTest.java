package com.carwash.service.impl;

import com.carwash.constant.FileConstants;
import com.carwash.constant.PhotoCategory;
import com.carwash.controller.dto.OrderMessageResponse;
import com.carwash.controller.dto.OrderPhotoResponse;
import com.carwash.entity.Member;
import com.carwash.entity.OrderMessage;
import com.carwash.entity.Reservation;
import com.carwash.entity.Employee;
import com.carwash.entity.OrderPhoto;
import com.carwash.entity.WalkInOrder;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.OrderMessageRepository;
import com.carwash.repository.OrderPhotoRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.WalkInOrderRepository;
import com.carwash.service.FileStorageService;
import com.carwash.service.OrderPhotoService;
import com.carwash.service.OrderPhotoService.OrderType;
import com.carwash.service.ReservationMailNotifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderPhotoServiceTest {

    @Mock
    private OrderPhotoRepository photoRepository;
    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private WalkInOrderRepository walkInOrderRepository;
    @Mock
    private EmployeeRepository employeeRepository;
    @Mock
    private FileStorageService fileStorageService;
    @Mock
    private OrderMessageRepository messageRepository;
    @Mock
    private ReservationMailNotifier mailNotifier;
    @InjectMocks
    private OrderPhotoService service;

    private final MockMultipartFile file =
            new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[]{1, 2, 3});

    @Test
    void uploadWalkInPhotoSavesCategoryAndOperator() {
        when(walkInOrderRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(new WalkInOrder()));
        when(photoRepository.countByWalkInOrderIdAndCategory(5L, PhotoCategory.INTERIOR)).thenReturn(0L);
        when(employeeRepository.findById(9L)).thenReturn(Optional.of(Employee.builder().id(9L).name("小王").build()));
        when(fileStorageService.uploadOrderPhoto(file)).thenReturn("http://files/carwash-order-photos/x.jpg");
        when(photoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderPhotoResponse res = service.upload(OrderType.WALK_IN, 5L, PhotoCategory.INTERIOR, file, 9L);

        ArgumentCaptor<OrderPhoto> saved = ArgumentCaptor.forClass(OrderPhoto.class);
        verify(photoRepository).save(saved.capture());
        assertThat(saved.getValue().getWalkInOrderId()).isEqualTo(5L);
        assertThat(saved.getValue().getReservationId()).isNull();
        assertThat(res.category()).isEqualTo("INTERIOR");
        assertThat(res.categoryLabel()).isEqualTo("車內");
        assertThat(res.employeeName()).isEqualTo("小王");
    }

    @Test
    void uploadReservationPhotoWithoutOperator() {
        when(reservationRepository.existsById(3L)).thenReturn(true);
        when(photoRepository.countByReservationIdAndCategory(3L, PhotoCategory.EXTERIOR)).thenReturn(2L);
        when(fileStorageService.uploadOrderPhoto(file)).thenReturn("u");
        when(photoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderPhotoResponse res = service.upload(OrderType.RESERVATION, 3L, PhotoCategory.EXTERIOR, file, null);

        assertThat(res.categoryLabel()).isEqualTo("車外");
        assertThat(res.employeeName()).isNull();
    }

    @Test
    void uploadRejectsMissingOrder() {
        when(reservationRepository.existsById(3L)).thenReturn(false);

        assertThatThrownBy(() -> service.upload(OrderType.RESERVATION, 3L, PhotoCategory.EXTERIOR, file, null))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(fileStorageService, never()).uploadOrderPhoto(any());
    }

    @Test
    void uploadRejectsWhenCategoryIsFull() {
        when(walkInOrderRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(new WalkInOrder()));
        when(photoRepository.countByWalkInOrderIdAndCategory(5L, PhotoCategory.EXTERIOR))
                .thenReturn((long) FileConstants.MAX_ORDER_PHOTOS_PER_CATEGORY);

        assertThatThrownBy(() -> service.upload(OrderType.WALK_IN, 5L, PhotoCategory.EXTERIOR, file, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("車外照片最多");
        verify(fileStorageService, never()).uploadOrderPhoto(any());
    }

    @Test
    void uploadRemovesFileWhenSaveFails() {
        when(reservationRepository.existsById(3L)).thenReturn(true);
        when(fileStorageService.uploadOrderPhoto(file)).thenReturn("u");
        when(photoRepository.save(any())).thenThrow(new RuntimeException("db down"));

        assertThatThrownBy(() -> service.upload(OrderType.RESERVATION, 3L, PhotoCategory.INTERIOR, file, null))
                .isInstanceOf(RuntimeException.class);
        verify(fileStorageService).delete("u");
    }

    @Test
    void deleteRemovesRowEvenIfFileDeleteFails() {
        OrderPhoto photo = OrderPhoto.builder().id(7L).url("u").category(PhotoCategory.INTERIOR).build();
        when(photoRepository.findById(7L)).thenReturn(Optional.of(photo));
        doThrow(new BusinessException("檔案刪除失敗")).when(fileStorageService).delete("u");

        service.delete(7L);

        verify(photoRepository).delete(photo);
    }

    private Reservation reservation(Member member) {
        return Reservation.builder().id(3L).member(member)
                .reservationDate(LocalDate.of(2026, 11, 20)).timeSlotStart(LocalTime.of(10, 0)).build();
    }

    @Test
    void saveMessageCreatesAndNotifiesMember() {
        Member member = Member.builder().id(1L).username("alice").email("a@x.tw").build();
        when(reservationRepository.findById(3L)).thenReturn(Optional.of(reservation(member)));
        when(messageRepository.findByReservationId(3L)).thenReturn(Optional.empty());
        when(messageRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        OrderMessageResponse res = service.saveMessage(OrderType.RESERVATION, 3L, "  右前門原本就有刮痕  ");

        ArgumentCaptor<OrderMessage> saved = ArgumentCaptor.forClass(OrderMessage.class);
        verify(messageRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getReservationId()).isEqualTo(3L);
        assertThat(saved.getValue().getMessage()).isEqualTo("右前門原本就有刮痕");
        assertThat(res.message()).isEqualTo("右前門原本就有刮痕");
        verify(mailNotifier).orderMessage(eq(member), contains("2026/11/20 10:00"), eq("右前門原本就有刮痕"), eq(true));
    }

    @Test
    void saveSameMessageDoesNotNotifyAgain() {
        when(reservationRepository.findById(3L)).thenReturn(Optional.of(reservation(new Member())));
        when(messageRepository.findByReservationId(3L))
                .thenReturn(Optional.of(OrderMessage.builder().reservationId(3L).message("已完成").build()));

        service.saveMessage(OrderType.RESERVATION, 3L, "已完成");

        verify(messageRepository, never()).saveAndFlush(any());
        verify(mailNotifier, never()).orderMessage(any(), anyString(), anyString(), anyBoolean());
    }

    @Test
    void saveBlankMessageDeletesExisting() {
        OrderMessage existing = OrderMessage.builder().walkInOrderId(5L).message("舊留言").build();
        when(walkInOrderRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(new WalkInOrder()));
        when(messageRepository.findByWalkInOrderId(5L)).thenReturn(Optional.of(existing));

        OrderMessageResponse res = service.saveMessage(OrderType.WALK_IN, 5L, "   ");

        verify(messageRepository).delete(existing);
        assertThat(res.message()).isNull();
        verify(mailNotifier, never()).orderMessage(any(), anyString(), anyString(), anyBoolean());
    }

    @Test
    void saveMessageTooLongRejected() {
        assertThatThrownBy(() -> service.saveMessage(OrderType.RESERVATION, 3L, "字".repeat(501)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("500");
    }
}
