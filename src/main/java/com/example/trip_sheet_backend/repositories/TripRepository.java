package com.example.trip_sheet_backend.repositories;

import java.util.UUID;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.Vehicle;

public interface TripRepository extends BaseRepository<Trip, UUID> {
  @Query("""
      select t from Trip t where t.isDeleted = false and t.tripStatus in :statuses
      and coalesce(t.startDate, t.pickupTime) between :earliest and :latest
      """)
  List<Trip> findReminderCandidates(long earliest, long latest, List<Trip.TripStatus> statuses);

  @Query("""
      select count(t) > 0 from Trip t where t.vendor.id = :tenantId and t.isDeleted = false
      and (t.driver.id = :driverId or t.vehicle.id = :vehicleId)
      and t.tripStatus not in :finished
      """)
  boolean hasOpenOwnerTrips(UUID tenantId, UUID driverId, UUID vehicleId, List<Trip.TripStatus> finished);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("""
      select o from OwnerCumDriver o where (o.driver.id = :driverId or o.vehicle.id = :vehicleId)
        and (o.isDeleted = false or o.tenant.id = :tenantId)
      """)
  List<com.example.trip_sheet_backend.models.OwnerCumDriver> lockAssignmentOwners(
      UUID tenantId, UUID driverId, UUID vehicleId);

  String TRIP_VISIBILITY = """
      (
        trip.tenant.id = :tenantId
        or trip.organisation.id = :tenantId
        or trip.assignedByVendor.id = :tenantId
        or trip.previousVendor.id = :tenantId
        or trip.clientVendor.id = :tenantId
        or (trip.vendor.id = :tenantId and (
          trip.assignedByVendor is null
          or (trip.isShareToPartner = true and trip.partnerResponseStatus = :acceptedStatus)
        ))
      )
      """;
  String ACTIVE_TRIP_STATUS = """
      (
        trip.tripStatus in :activeStatuses
        or (trip.tripStatus = :sosStatus and trip.sosPreviousTripStatus in :activeStatuses)
      )
      """;

  boolean existsByTripCode(String tripCode);

  @Query("""
      select vehicle
      from Vehicle vehicle
      left join fetch vehicle.vehicleType
      where vehicle.isDeleted = false
        and exists (
          select 1
          from Trip trip
          where trip.vehicle = vehicle
            and trip.isDeleted = false
            and coalesce(trip.startDate, trip.pickupTime) >= :startDate
            and coalesce(trip.endDate, trip.startDate, trip.pickupTime) <= :endDate
            and
      """ + ACTIVE_TRIP_STATUS + """
            and
      """ + TRIP_VISIBILITY + """
        )
      order by vehicle.vehicleNumber, vehicle.id
      """)
  List<Vehicle> findVehiclesOnActiveTrips(
      @Param("tenantId") UUID tenantId,
      @Param("startDate") long startDate,
      @Param("endDate") long endDate,
      @Param("activeStatuses") List<Trip.TripStatus> activeStatuses,
      @Param("sosStatus") Trip.TripStatus sosStatus,
      @Param("acceptedStatus") Trip.PartnerResponseStatus acceptedStatus);

  @Query("""
      select distinct trip.vehicle.id
      from Trip trip
      where trip.vehicle.id in :vehicleIds
        and trip.isDeleted = false
        and
      """ + ACTIVE_TRIP_STATUS)
  List<UUID> findVehicleIdsOnActiveDuties(
      @Param("vehicleIds") List<UUID> vehicleIds,
      @Param("activeStatuses") List<Trip.TripStatus> activeStatuses,
      @Param("sosStatus") Trip.TripStatus sosStatus);

  @EntityGraph(attributePaths = {"dutyType", "stops"})
  @Query("""
      select trip
      from Trip trip
      where trip.vehicle.id in :vehicleIds
        and trip.isDeleted = false
        and (trip.tripStatus is null or trip.tripStatus not in :excludedStatuses)
        and coalesce(trip.startDate, trip.pickupTime) <= :endDate
        and coalesce(trip.endDate, trip.startDate, trip.pickupTime) >= :startDate
        and
      """ + TRIP_VISIBILITY + """
      order by coalesce(trip.startDate, trip.pickupTime), trip.id
      """)
  List<Trip> findVehicleBookings(
      @Param("tenantId") UUID tenantId,
      @Param("vehicleIds") List<UUID> vehicleIds,
      @Param("startDate") long startDate,
      @Param("endDate") long endDate,
      @Param("excludedStatuses") List<Trip.TripStatus> excludedStatuses,
      @Param("acceptedStatus") Trip.PartnerResponseStatus acceptedStatus);

  List<Trip> findByVendor_IdAndAssignedByVendor_IdIsNotNullAndIsShareToPartnerTrueAndPartnerResponseStatusAndIsDeletedFalseOrderByPickupTimeAsc(
      UUID vendorId, Trip.PartnerResponseStatus partnerResponseStatus);

  List<Trip> findAllByParentTrip_IdAndIsDeletedFalse(UUID parentTripId);

  @Query("""
      select distinct trip
      from Trip trip
      left join fetch trip.stops
      where trip.isDeleted = false
        and (
          trip.startDate between :fromDate and :toDate
          or (trip.startDate is null and trip.pickupTime between :fromDate and :toDate)
        )
        and (
          trip.tenant.id = :tenantId
          or trip.organisation.id = :tenantId
          or trip.vendor.id = :tenantId
          or trip.assignedByVendor.id = :tenantId
          or trip.previousVendor.id = :tenantId
          or trip.clientVendor.id = :tenantId
        )
      order by trip.startDate asc
      """)
  List<Trip> findAttentionCandidates(
      @Param("tenantId") UUID tenantId,
      @Param("fromDate") Long fromDate,
      @Param("toDate") Long toDate);

  @Query("""
      select count(trip)
      from Trip trip
      where (trip.tenant.id = :tenantId or trip.organisation.id = :tenantId)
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
      where (trip.tenant.id = :tenantId or trip.organisation.id = :tenantId)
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
