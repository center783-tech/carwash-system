package com.carwash.service;

import com.carwash.entity.Vehicle;

import java.util.List;

public interface VehicleService {

    Vehicle addVehicle(Long memberId, Vehicle vehicle);

    List<Vehicle> listByMember(Long memberId);

    /** 車輛不屬於 memberId 時丟 AccessDeniedException（403） */
    Vehicle update(Long memberId, Long vehicleId, Vehicle updates);

    /** 車輛不屬於 memberId 時丟 AccessDeniedException（403） */
    void delete(Long memberId, Long vehicleId);
}
