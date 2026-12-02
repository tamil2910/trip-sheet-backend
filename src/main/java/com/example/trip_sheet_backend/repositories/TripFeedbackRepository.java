package com.example.trip_sheet_backend.repositories;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.TripFeedback;

public interface TripFeedbackRepository extends BaseRepository<TripFeedback, UUID> {
    boolean existsByTrip_IdAndPassenger_Id(UUID tripId, UUID passengerId);

    Optional<TripFeedback> findByTrip_IdAndPassenger_Id(UUID tripId, UUID passengerId);

    @Query("""
        SELECT feedback FROM TripFeedback feedback
        WHERE (feedback.isDeleted = false OR feedback.isDeleted IS NULL)
          AND feedback.passenger.userAccount.id = :userId
        ORDER BY feedback.createdAt DESC
        """)
    Page<TripFeedback> findAllVisibleToPassenger(@Param("userId") UUID userId, Pageable pageable);

    @Query("""
        SELECT feedback FROM TripFeedback feedback
        LEFT JOIN feedback.trip trip
        LEFT JOIN trip.tenant tripTenant
        LEFT JOIN trip.vendor tripVendor
        LEFT JOIN trip.assignedByVendor assignedByVendor
        LEFT JOIN trip.previousVendor previousVendor
        LEFT JOIN trip.organisation tripOrganisation
        LEFT JOIN trip.clientVendor clientVendor
        WHERE (feedback.isDeleted = false OR feedback.isDeleted IS NULL)
          AND (
            feedback.executedVendorId = :tenantId
            OR feedback.originVendorId = :tenantId
            OR feedback.organisationId = :tenantId
            OR tripTenant.id = :tenantId
            OR tripVendor.id = :tenantId
            OR assignedByVendor.id = :tenantId
            OR previousVendor.id = :tenantId
            OR tripOrganisation.id = :tenantId
            OR clientVendor.id = :tenantId
          )
        ORDER BY feedback.createdAt DESC
        """)
    Page<TripFeedback> findAllVisibleToTenant(@Param("tenantId") UUID tenantId, Pageable pageable);
}