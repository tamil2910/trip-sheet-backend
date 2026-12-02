package com.example.trip_sheet_backend.repositories;

import java.util.UUID;
import java.util.List;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.TripSosEvent;

public interface TripSosEventRepository extends BaseRepository<TripSosEvent, UUID> {
    List<TripSosEvent> findAllByTrip_IdAndResolvedAtIsNullAndIsDeletedFalseOrderByTriggeredAtAsc(UUID tripId);
}
