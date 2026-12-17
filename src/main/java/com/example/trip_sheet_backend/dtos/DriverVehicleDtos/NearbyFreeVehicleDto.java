package com.example.trip_sheet_backend.dtos.DriverVehicleDtos;

import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleDriverMappingResponseDto.DriverSummary;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleDriverMappingResponseDto.VehicleSummary;

public record NearbyFreeVehicleDto(
    VehicleSummary vehicle,
    DriverSummary driver,
    double distanceKm,
    long locationRecordedAt
) {}
