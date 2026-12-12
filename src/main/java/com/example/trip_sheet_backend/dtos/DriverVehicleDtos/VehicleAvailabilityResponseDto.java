package com.example.trip_sheet_backend.dtos.DriverVehicleDtos;

import java.util.List;
import java.util.UUID;

import com.example.trip_sheet_backend.models.Trip.TripCategory;
import com.example.trip_sheet_backend.models.Trip.TripStatus;
import com.example.trip_sheet_backend.models.Trip.TripType;
import com.example.trip_sheet_backend.models.TripStop.StopType;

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
      long endTime,
      TripType tripType,
      TripCategory tripCategory,
      String dutyTypeName,
      String city,
      Long pickupTime,
      List<Stop> stops
  ) {}

  public record Stop(Integer sequenceNumber, StopType stopType, String address) {}
}
