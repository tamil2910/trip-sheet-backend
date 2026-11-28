package com.example.trip_sheet_backend.repositories;

import java.util.UUID;
import java.util.List;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.Trip;

public interface TripRepository extends BaseRepository<Trip, UUID> {
  boolean existsByTripCode(String tripCode);

  List<Trip> findByVendor_IdAndAssignedByVendor_IdIsNotNullAndIsShareToPartnerTrueAndPartnerResponseStatusAndIsDeletedFalseOrderByPickupTimeAsc(
      UUID vendorId, Trip.PartnerResponseStatus partnerResponseStatus);

  long countByTenant_IdAndStartDateBetweenAndIsDeletedFalse(UUID tenantId, Long startDate, Long endDate);

  long countByTenant_IdAndStartDateBetweenAndIsDeletedFalseAndTripStatus(
      UUID tenantId, Long startDate, Long endDate, Trip.TripStatus status);
}
