package com.example.trip_sheet_backend.dtos.TripDtos;

import java.util.UUID;

import com.example.trip_sheet_backend.models.Trip;

public record TripSosResolutionResponseDTO(
        UUID tripId,
        Trip.TripStatus tripStatus,
        Long resolvedAt,
        UUID resolvedByUserId,
        UUID resolvedByPassengerId,
        String resolutionReason,
        int resolvedEventCount) {
}
