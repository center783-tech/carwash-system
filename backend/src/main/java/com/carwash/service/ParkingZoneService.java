package com.carwash.service;

import com.carwash.controller.dto.SlotAvailabilityResponse;
import com.carwash.controller.dto.ZoneAvailabilityResponse;
import com.carwash.entity.ParkingZone;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface ParkingZoneService {

    /** branchId 為 null 列出全部分店（只有總部會傳 null） */
    List<ParkingZone> listAll(Long branchId);

    ParkingZone getById(Long id);

    ParkingZone create(Long branchId, String name, int capacity, Integer status);

    ParkingZone update(Long id, String name, int capacity, Integer status);

    /** 列出啟用中的車位區，以及在指定日期時段（依服務時長計算結束時間）內各區的剩餘車位 */
    List<ZoneAvailabilityResponse> availability(Long branchId, LocalDate date, LocalTime start, List<Long> serviceIds);

    /** 指定日期下，每個「整段落在營業班別內」的時段（刻度見 BusinessHours.SLOT_STEP_MINUTES）所有啟用車位區加總的剩餘車位 */
    List<SlotAvailabilityResponse> slotAvailability(Long branchId, LocalDate date, List<Long> serviceIds);
}
