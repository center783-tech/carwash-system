package com.carwash.service.impl;

import com.carwash.constant.ShiftPeriod;
import com.carwash.controller.dto.SlotAvailabilityResponse;
import com.carwash.entity.ParkingZone;
import com.carwash.entity.ServiceItem;
import com.carwash.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** 整天時段的剩餘車位：10 分鐘一格、重疊與邊界、多區加總，而且只查一次資料庫 */
@ExtendWith(MockitoExtension.class)
class ParkingZoneSlotAvailabilityTest {

    private static final LocalDate DATE = LocalDate.of(2027, 3, 9);

    @Mock private ParkingZoneRepository parkingZoneRepository;
    @Mock private ReservationRepository reservationRepository;
    @Mock private ServiceItemRepository serviceItemRepository;
    @Mock private SessionOverrideRepository sessionOverrideRepository;
    @Mock private WalkInOrderRepository walkInOrderRepository;
    @InjectMocks private ParkingZoneServiceImpl service;

    @BeforeEach
    void setUp() {
        lenient().when(serviceItemRepository.findById(1L)).thenReturn(Optional.of(
                ServiceItem.builder().id(1L).branchId(1L).durationMinutes(30).build()));
        lenient().when(parkingZoneRepository.findByBranchIdAndStatusOrderByIdAsc(1L, 1)).thenReturn(List.of(
                ParkingZone.builder().id(1L).name("A").capacity(1).status(1).build(),
                ParkingZone.builder().id(2L).name("B").capacity(2).status(1).build()));
    }

    @Test
    void listsEveryTenMinutes_onlyWhereServiceFitsInShift() {
        List<String> times = slots().stream().map(SlotAvailabilityResponse::getTime).toList();

        // 上午 08:00～11:30、下午 13:00～16:30，各 22 格；午休與晚班不出現
        assertThat(times).hasSize(44).startsWith("08:00", "08:10", "08:20").endsWith("16:20", "16:30");
        assertThat(times).contains("11:30", "13:00").doesNotContain("11:40", "12:00", "12:50", "16:40", "19:00");
    }

    @Test
    void eveningOpened_addsEveningSlots() {
        when(sessionOverrideRepository.overridesFor(1L, DATE)).thenReturn(Map.of(ShiftPeriod.EVENING, true));

        assertThat(slots()).hasSize(44 + 16).last().extracting(SlotAvailabilityResponse::getTime).isEqualTo("21:30");
    }

    @Test
    void overlapReducesSeats_touchingEdgesDoNot() {
        // A 區 10:00～11:00 有預約；30 分鐘的服務 09:30 做到 10:00、11:00 開始都剛好接續
        when(reservationRepository.findSeatUses(List.of(1L, 2L), DATE)).thenReturn(List.of(use(1L, "10:00", "11:00")));

        Map<String, Integer> left = left();

        assertThat(left).containsEntry("09:30", 3).containsEntry("09:40", 2).containsEntry("10:00", 2)
                .containsEntry("10:50", 2).containsEntry("11:00", 3);
    }

    @Test
    void addsReservationsAndWalkInsPerZone_neverBelowZero() {
        when(reservationRepository.findSeatUses(List.of(1L, 2L), DATE)).thenReturn(List.of(
                use(1L, "10:00", "10:30"), use(1L, "10:00", "10:30"), use(2L, "10:00", "10:30")));
        when(walkInOrderRepository.findActiveSeatUses(List.of(1L, 2L), DATE)).thenReturn(List.of(use(2L, "10:07", "10:37")));

        Map<String, Integer> left = left();

        // A 區超收也只算 0，不會扣到 B 區；現場單的開始時間不在刻度上也照重疊計算
        assertThat(left).containsEntry("09:30", 3).containsEntry("09:40", 0).containsEntry("10:00", 0).containsEntry("10:30", 2)
                .containsEntry("10:40", 3);
    }

    @Test
    void missingTimes_doNotOccupy() {
        when(walkInOrderRepository.findActiveSeatUses(List.of(1L, 2L), DATE)).thenReturn(List.of(
                new SeatUse(1L, LocalTime.of(10, 0), null)));

        assertThat(left()).containsEntry("10:00", 3);
    }

    @Test
    void queriesDatabaseOncePerDay() {
        slots();

        verify(reservationRepository, times(1)).findSeatUses(any(), any());
        verify(walkInOrderRepository, times(1)).findActiveSeatUses(any(), any());
        verifyNoMoreInteractions(reservationRepository, walkInOrderRepository);
    }

    private List<SlotAvailabilityResponse> slots() {
        return service.slotAvailability(1L, DATE, List.of(1L));
    }

    private Map<String, Integer> left() {
        return slots().stream().collect(Collectors.toMap(SlotAvailabilityResponse::getTime, SlotAvailabilityResponse::getAvailable));
    }

    private static SeatUse use(Long zoneId, String start, String end) {
        return new SeatUse(zoneId, LocalTime.parse(start), LocalTime.parse(end));
    }
}
