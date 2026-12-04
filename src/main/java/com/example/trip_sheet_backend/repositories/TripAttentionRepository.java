package com.example.trip_sheet_backend.repositories;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.trip_sheet_backend.models.TripAttention;

public interface TripAttentionRepository extends JpaRepository<TripAttention, UUID> {
    List<TripAttention> findAllByTrip_IdIn(Collection<UUID> tripIds);

    void deleteByTrip_Id(UUID tripId);

    void deleteByTrip_IdAndReasonIn(UUID tripId, Collection<TripAttention.Reason> reasons);
}
