package com.carwash.service.impl;

import com.carwash.constant.BusinessHours;
import com.carwash.controller.dto.SlotAvailabilityResponse;
import com.carwash.controller.dto.ZoneAvailabilityResponse;
import com.carwash.entity.ParkingZone;
import com.carwash.entity.ServiceItem;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.SessionOverrideRepository;
import com.carwash.repository.ParkingZoneRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.SeatUse;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.repository.WalkInOrderRepository;
import com.carwash.service.ParkingZoneService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class ParkingZoneServiceImpl implements ParkingZoneService {

    private static final DateTimeFormatter SLOT_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final ParkingZoneRepository parkingZoneRepository;
    private final ReservationRepository reservationRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final SessionOverrideRepository sessionOverrideRepository;
    private final WalkInOrderRepository walkInOrderRepository;

    @Override
    @Transactional(readOnly = true)
    public ParkingZone getById(Long id) {
        return parkingZoneRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("ParkingZone", id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ParkingZone> listAll(Long branchId) {
        return (branchId == null ? parkingZoneRepository.findAll() : parkingZoneRepository.findByBranchId(branchId)).stream()
                .sorted(Comparator.comparing(ParkingZone::getId))
                .toList();
    }

    @Override
    public ParkingZone create(Long branchId, String name, int capacity, Integer status) {
        String trimmed = name.trim();
        if (parkingZoneRepository.existsByBranchIdAndName(branchId, trimmed)) {
            throw new BusinessException("已有同名的車位區");
        }
        return parkingZoneRepository.save(ParkingZone.builder()
                .branchId(branchId)
                .name(trimmed)
                .capacity(capacity)
                .status(status == null ? 1 : status)
                .build());
    }

    @Override
    public ParkingZone update(Long id, String name, int capacity, Integer status) {
        ParkingZone zone = parkingZoneRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("ParkingZone", id));
        String trimmed = name.trim();
        if (parkingZoneRepository.existsByBranchIdAndNameAndIdNot(zone.getBranchId(), trimmed, id)) {
            throw new BusinessException("已有同名的車位區");
        }
        zone.setName(trimmed);
        zone.setCapacity(capacity);
        if (status != null) {
            zone.setStatus(status);
        }
        return parkingZoneRepository.save(zone);
    }

    /** 一筆預約選多項服務時，所需時間是各項服務時長加總 */
    private int totalDuration(Long branchId, List<Long> serviceIds) {
        return serviceIds.stream().distinct()
                .map(id -> serviceItemRepository.findById(id)
                        .filter(s -> branchId.equals(s.getBranchId()))
                        .orElseThrow(() -> ResourceNotFoundException.of("ServiceItem", id)))
                .mapToInt(ServiceItem::getDurationMinutes)
                .sum();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ZoneAvailabilityResponse> availability(Long branchId, LocalDate date, LocalTime start, List<Long> serviceIds) {
        LocalTime end = start.plusMinutes(totalDuration(branchId, serviceIds));

        return parkingZoneRepository.findByBranchIdAndStatusOrderByIdAsc(branchId, 1).stream()
                .map(zone -> {
                    long used = usedSeats(zone.getId(), date, start, end);
                    int available = (int) Math.max(zone.getCapacity() - used, 0);
                    return new ZoneAvailabilityResponse(zone.getId(), zone.getName(), zone.getCapacity(), available);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SlotAvailabilityResponse> slotAvailability(Long branchId, LocalDate date, List<Long> serviceIds) {
        int duration = totalDuration(branchId, serviceIds);
        List<ParkingZone> zones = parkingZoneRepository.findByBranchIdAndStatusOrderByIdAsc(branchId, 1);

        var overrides = sessionOverrideRepository.overridesFor(branchId, date);

        // 當天佔位的預約與現場單一次查出來，再逐格計算；不要在迴圈裡查資料庫
        List<SeatUse> uses = seatUses(zones, date);

        // 只列出「做得完」的時段：沒營業的班別、午休，以及做完會超過該班下班時間的時段都不會出現
        List<SlotAvailabilityResponse> slots = new ArrayList<>();
        for (LocalTime start = BusinessHours.firstStart(); start.isBefore(BusinessHours.lastEnd());
             start = start.plusMinutes(BusinessHours.SLOT_STEP_MINUTES)) {
            if (!BusinessHours.fits(overrides, start, duration)) continue;
            LocalTime slotStart = start;
            LocalTime end = start.plusMinutes(duration);
            int available = 0;
            for (ParkingZone zone : zones) {
                long used = uses.stream()
                        .filter(u -> zone.getId().equals(u.zoneId()) && u.overlaps(slotStart, end))
                        .count();
                available += (int) Math.max(zone.getCapacity() - used, 0);
            }
            slots.add(new SlotAvailabilityResponse(start.format(SLOT_FORMAT), available));
        }
        return slots;
    }

    /** 這些車位區當天所有佔位的時間，條件和 usedSeats 相同（只差沒有限定時段） */
    private List<SeatUse> seatUses(List<ParkingZone> zones, LocalDate date) {
        if (zones.isEmpty()) return List.of();
        List<Long> zoneIds = zones.stream().map(ParkingZone::getId).toList();
        List<SeatUse> uses = new ArrayList<>(reservationRepository.findSeatUses(zoneIds, date));
        uses.addAll(walkInOrderRepository.findActiveSeatUses(zoneIds, date));
        return uses;
    }

    /** 已用車位 = 線上預約 + 還沒完成的現場單（兩邊共用名額） */
    private long usedSeats(Long zoneId, LocalDate date, LocalTime start, LocalTime end) {
        return reservationRepository.countOverlapping(zoneId, date, start, end)
                + walkInOrderRepository.countActiveInZoneOverlapping(zoneId, date, start, end);
    }
}
