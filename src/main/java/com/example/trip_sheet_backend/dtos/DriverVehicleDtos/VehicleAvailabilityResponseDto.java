package com.example.trip_sheet_backend.dtos.DriverVehicleDtos;

import java.util.List;
import java.util.UUID;

import com.example.trip_sheet_backend.models.Trip.TripStatus;

public record VehicleAvailabilityResponseDto(
    long startDate,
    long endDate,
    List<VehicleDriverMappingResponseDto> vehicles,
    List<Booking> bookings,
    long freeCount,
    long bookedCount
) {
  public record Booking(
      UUID tripId,
      String tripCode,
      UUID vehicleId,
      UUID driverId,
      TripStatus status,
      long startTime,
      long endTime
  ) {}
}
