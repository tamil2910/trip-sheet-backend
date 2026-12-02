package com.example.trip_sheet_backend.dtos.TripDtos;

import java.util.UUID;

import com.example.trip_sheet_backend.models.TripSosEvent;

public record TripSosResponseDTO(
        UUID id,
        UUID tripId,
        UUID passengerId,
        Long triggeredAt,
        Double latitude,
        Double longitude,
        TripSosEvent.TriggerSource triggerSource) {

    public static TripSosResponseDTO from(TripSosEvent event) {
        return new TripSosResponseDTO(
                event.getId(),
                event.getTrip().getId(),
                event.getPassenger().getId(),
                event.getTriggeredAt(),
                event.getLatitude(),
                event.getLongitude(),
                event.getTriggerSource());
    }
}
