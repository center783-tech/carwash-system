package com.carwash.service.impl;

import com.carwash.controller.dto.SlotAvailabilityResponse;
import com.carwash.controller.dto.ZoneAvailabilityResponse;
import com.carwash.entity.ParkingZone;
import com.carwash.entity.ServiceItem;
import com.carwash.exception.BusinessException;
import com.carwash.exception.ResourceNotFoundException;
import com.carwash.repository.ParkingZoneRepository;
import com.carwash.repository.ReservationRepository;
import com.carwash.repository.ServiceItemRepository;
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

    // 會員可預約的時段範圍，需與前端建立預約的時段選項一致
    private static final LocalTime SLOT_FIRST = LocalTime.of(9, 0);
    private static final LocalTime SLOT_LAST = LocalTime.of(20, 0);
    private static final int SLOT_STEP_MINUTES = 30;
    private static final DateTimeFormatter SLOT_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final ParkingZoneRepository parkingZoneRepository;
    private final ReservationRepository reservationRepository;
    private final ServiceItemRepository serviceItemRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ParkingZone> listAll() {
        return parkingZoneRepository.findAll().stream()
                .sorted(Comparator.comparing(ParkingZone::getId))
                .toList();
    }

    @Override
    public ParkingZone create(String name, int capacity, Integer status) {
        String trimmed = name.trim();
        if (parkingZoneRepository.existsByName(trimmed)) {
            throw new BusinessException("已有同名的車位區");
        }
        return parkingZoneRepository.save(ParkingZone.builder()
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
        if (parkingZoneRepository.existsByNameAndIdNot(trimmed, id)) {
            throw new BusinessException("已有同名的車位區");
        }
        zone.setName(trimmed);
        zone.setCapacity(capacity);
        if (status != null) {
            zone.setStatus(status);
        }
        return parkingZoneRepository.save(zone);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ZoneAvailabilityResponse> availability(LocalDate date, LocalTime start, Long serviceId) {
        ServiceItem serviceItem = serviceItemRepository.findById(serviceId)
                .orElseThrow(() -> ResourceNotFoundException.of("ServiceItem", serviceId));
        LocalTime end = start.plusMinutes(serviceItem.getDurationMinutes());

        return parkingZoneRepository.findByStatusOrderByIdAsc(1).stream()
                .map(zone -> {
                    long used = reservationRepository.countOverlapping(zone.getId(), date, start, end);
                    int available = (int) Math.max(zone.getCapacity() - used, 0);
                    return new ZoneAvailabilityResponse(zone.getId(), zone.getName(), zone.getCapacity(), available);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SlotAvailabilityResponse> slotAvailability(LocalDate date, Long serviceId) {
        ServiceItem serviceItem = serviceItemRepository.findById(serviceId)
                .orElseThrow(() -> ResourceNotFoundException.of("ServiceItem", serviceId));
        List<ParkingZone> zones = parkingZoneRepository.findByStatusOrderByIdAsc(1);

        List<SlotAvailabilityResponse> slots = new ArrayList<>();
        for (LocalTime start = SLOT_FIRST; !start.isAfter(SLOT_LAST); start = start.plusMinutes(SLOT_STEP_MINUTES)) {
            LocalTime end = start.plusMinutes(serviceItem.getDurationMinutes());
            int available = 0;
            for (ParkingZone zone : zones) {
                long used = reservationRepository.countOverlapping(zone.getId(), date, start, end);
                available += (int) Math.max(zone.getCapacity() - used, 0);
            }
            slots.add(new SlotAvailabilityResponse(start.format(SLOT_FORMAT), available));
        }
        return slots;
    }
}
