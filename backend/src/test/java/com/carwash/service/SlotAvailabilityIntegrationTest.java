package com.carwash.service;

import com.carwash.constant.BusinessHours;
import com.carwash.constant.ReservationStatus;
import com.carwash.constant.WalkInOrderStatus;
import com.carwash.controller.dto.SlotAvailabilityResponse;
import com.carwash.entity.*;
import com.carwash.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** 整天一次查出來再計算的結果，要和「每個時段、每個車位區各查一次」的 SQL 完全相同，所以用真的資料庫比對 */
@SpringBootTest
class SlotAvailabilityIntegrationTest {

    private static final LocalDate DATE = LocalDate.of(2031, 5, 14);

    @Autowired ParkingZoneService parkingZoneService;
    @Autowired ParkingZoneRepository parkingZoneRepository;
    @Autowired ReservationRepository reservationRepository;
    @Autowired WalkInOrderRepository walkInOrderRepository;
    @Autowired ServiceItemRepository serviceItemRepository;
    @Autowired MemberRepository memberRepository;
    @Autowired VehicleRepository vehicleRepository;
    @Autowired JdbcTemplate db;

    private final String tag = UUID.randomUUID().toString().substring(0, 8);
    private Member member;
    private Vehicle vehicle;
    private ServiceItem service;
    private final List<ParkingZone> zones = new ArrayList<>();

    @BeforeEach
    void setUp() {
        member = memberRepository.save(Member.builder().username("it_slot_" + tag).password("x").phone("0912345678").build());
        vehicle = vehicleRepository.save(Vehicle.builder().member(member).plateNumber("SLT-1234").build());
        service = serviceItemRepository.save(ServiceItem.builder().branchId(1L).name("it_slot_" + tag)
                .price(new BigDecimal("100")).durationMinutes(50).build());
        for (int capacity : new int[]{1, 3, 6}) {
            zones.add(parkingZoneRepository.save(ParkingZone.builder().branchId(1L)
                    .name("it" + tag + capacity).capacity(capacity).status(1).build()));
        }
        // 停用的區不計入
        zones.add(parkingZoneRepository.save(ParkingZone.builder().branchId(1L).name("it" + tag + "off").capacity(9).status(0).build()));
    }

    @AfterEach
    void cleanUp() {
        db.update("delete from reservations where member_id = ?", member.getId());
        db.update("delete from walk_in_orders where plate_number = ?", tag);
        zones.forEach(z -> db.update("delete from parking_zones where id = ?", z.getId()));
        db.update("delete from services where id = ?", service.getId());
        db.update("delete from vehicles where id = ?", vehicle.getId());
        db.update("delete from members where id = ?", member.getId());
    }

    @Test
    void sameResultAsQueryingEverySlot() {
        Random random = new Random(20310514);
        for (int i = 0; i < 60; i++) {
            ParkingZone zone = zones.get(random.nextInt(zones.size()));
            LocalTime start = LocalTime.of(8, 0).plusMinutes(random.nextInt(13 * 60)); // 包含舊資料不在刻度上的時間
            LocalTime end = start.plusMinutes(10 + random.nextInt(110));
            LocalDate date = i % 10 == 0 ? DATE.plusDays(1) : DATE; // 別天的不能算進來
            if (i % 3 != 0) {
                reservation(zone, date, start, end, ReservationStatus.values()[random.nextInt(ReservationStatus.values().length)]);
            } else {
                walkIn(zone, date, start, end, WalkInOrderStatus.values()[random.nextInt(WalkInOrderStatus.values().length)], i % 4 == 0);
            }
        }

        List<SlotAvailabilityResponse> slots = parkingZoneService.slotAvailability(1L, DATE, List.of(service.getId()));

        assertThat(slots).hasSizeGreaterThan(30);
        List<Integer> expected = slots.stream().map(s -> bySql(LocalTime.parse(s.getTime()))).toList();
        assertThat(slots).extracting(SlotAvailabilityResponse::getAvailable).isEqualTo(expected);
        assertThat(expected.stream().distinct().count()).isGreaterThan(3); // 確認資料真的有造成差異
    }

    @Test
    void edgesCancelledAndCompleted() {
        ParkingZone zone = zones.get(0); // 只有 1 個車位
        int empty = seats("10:00");
        reservation(zone, DATE, LocalTime.of(10, 0), LocalTime.of(11, 0), ReservationStatus.CANCELLED);
        walkIn(zone, DATE, LocalTime.of(10, 0), LocalTime.of(11, 0), WalkInOrderStatus.COMPLETED, false);
        walkIn(zone, DATE, LocalTime.of(10, 0), LocalTime.of(11, 0), WalkInOrderStatus.CHECKED_IN, true); // 已刪除
        assertThat(seats("10:00")).isEqualTo(empty);

        // 已完成的線上預約仍佔位（和原本相同）；服務 50 分鐘，09:10 做到 10:00 與 11:00 開始都剛好接續
        reservation(zone, DATE, LocalTime.of(10, 0), LocalTime.of(11, 0), ReservationStatus.COMPLETED);
        assertThat(Map.of("09:10", seats("09:10"), "09:20", seats("09:20"), "10:50", seats("10:50"), "11:00", seats("11:00")))
                .isEqualTo(Map.of("09:10", empty, "09:20", empty - 1, "10:50", empty - 1, "11:00", empty));
    }

    private int seats(String time) {
        return parkingZoneService.slotAvailability(1L, DATE, List.of(service.getId())).stream()
                .filter(s -> s.getTime().equals(time)).findFirst().orElseThrow().getAvailable();
    }

    /** 原本的算法：每區各查一次 */
    private int bySql(LocalTime start) {
        LocalTime end = start.plusMinutes(service.getDurationMinutes());
        assertThat(BusinessHours.onSlot(start)).isTrue();
        return parkingZoneRepository.findByBranchIdAndStatusOrderByIdAsc(1L, 1).stream()
                .mapToInt(z -> (int) Math.max(z.getCapacity()
                        - reservationRepository.countOverlapping(z.getId(), DATE, start, end)
                        - walkInOrderRepository.countActiveInZoneOverlapping(z.getId(), DATE, start, end), 0))
                .sum();
    }

    private void reservation(ParkingZone zone, LocalDate date, LocalTime start, LocalTime end, ReservationStatus status) {
        reservationRepository.save(Reservation.builder().member(member).vehicle(vehicle).serviceItem(service)
                .branchId(1L).zone(zone).reservationDate(date).timeSlotStart(start).timeSlotEnd(end)
                .status(status).totalAmount(new BigDecimal("100")).build());
    }

    private void walkIn(ParkingZone zone, LocalDate date, LocalTime start, LocalTime end, WalkInOrderStatus status, boolean deleted) {
        walkInOrderRepository.save(WalkInOrder.builder().plateNumber(tag).zone(zone).orderDate(date).orderTime(start)
                .estimatedEndTime(end).status(status).deleted(deleted).originalAmount(new BigDecimal("100")).build());
    }
}
