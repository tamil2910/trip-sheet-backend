package com.example.trip_sheet_backend.repositories;

import java.util.UUID;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.Trip;

public interface TripRepository extends BaseRepository<Trip, UUID> {
  boolean existsByTripCode(String tripCode);

  List<Trip> findByVendor_IdAndAssignedByVendor_IdIsNotNullAndIsShareToPartnerTrueAndPartnerResponseStatusAndIsDeletedFalseOrderByPickupTimeAsc(
      UUID vendorId, Trip.PartnerResponseStatus partnerResponseStatus);

  List<Trip> findAllByParentTrip_IdAndIsDeletedFalse(UUID parentTripId);

  @Query("""
      select count(trip)
      from Trip trip
      where trip.tenant.id = :tenantId
        and trip.startDate between :startDate and :endDate
        and trip.isDeleted = false
        and (:organisationId is null or trip.organisation.id = :organisationId)
        and (:vendorId is null or trip.vendor.id = :vendorId)
        and (:driverId is null or trip.driver.id = :driverId)
        and (:vehicleId is null or trip.vehicle.id = :vehicleId)
      """)
  long countTripsForAnalysis(
      @Param("tenantId") UUID tenantId,
      @Param("startDate") Long startDate,
      @Param("endDate") Long endDate,
      @Param("organisationId") UUID organisationId,
      @Param("vendorId") UUID vendorId,
      @Param("driverId") UUID driverId,
      @Param("vehicleId") UUID vehicleId);

  @Query("""
      select count(trip)
      from Trip trip
      where trip.tenant.id = :tenantId
        and trip.startDate between :startDate and :endDate
        and trip.isDeleted = false
        and trip.tripStatus = :status
        and (:organisationId is null or trip.organisation.id = :organisationId)
        and (:vendorId is null or trip.vendor.id = :vendorId)
        and (:driverId is null or trip.driver.id = :driverId)
        and (:vehicleId is null or trip.vehicle.id = :vehicleId)
      """)
  long countCompletedTripsForAnalysis(
      @Param("tenantId") UUID tenantId,
      @Param("startDate") Long startDate,
      @Param("endDate") Long endDate,
      @Param("status") Trip.TripStatus status,
      @Param("organisationId") UUID organisationId,
      @Param("vendorId") UUID vendorId,
      @Param("driverId") UUID driverId,
      @Param("vehicleId") UUID vehicleId);
}
