package com.example.trip_sheet_backend.repositories;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.trip_sheet_backend.models.TripLocationUpdate;
import com.example.trip_sheet_backend.models.Trip;

public interface TripLocationUpdateRepository extends JpaRepository<TripLocationUpdate, UUID> {
  @Query("""
      select point
      from TripLocationUpdate point
      join fetch point.trip trip
      where trip.vehicle.id in :vehicleIds
        and trip.isDeleted = false
        and point.recordedAt <= :asOf
        and
      """ + TripRepository.TRIP_VISIBILITY + """
        and not exists (
          select 1
          from TripLocationUpdate newer
          join newer.trip trip
          where trip.vehicle.id = point.trip.vehicle.id
            and trip.isDeleted = false
            and newer.recordedAt <= :asOf
            and (newer.recordedAt > point.recordedAt
              or (newer.recordedAt = point.recordedAt and newer.receivedAt > point.receivedAt))
            and
      """ + TripRepository.TRIP_VISIBILITY + """
        )
      order by point.id
      """)
  List<TripLocationUpdate> findLastVisiblePointsByVehicle(
      @Param("vehicleIds") List<UUID> vehicleIds,
      @Param("tenantId") UUID tenantId,
      @Param("asOf") long asOf,
      @Param("acceptedStatus") Trip.PartnerResponseStatus acceptedStatus);

  Optional<TripLocationUpdate> findFirstByTrip_IdOrderByRecordedAtDesc(UUID tripId);

  @Query("""
      select point
      from TripLocationUpdate point
      where point.trip.id in :tripIds
        and point.receivedAt = (
          select max(latest.receivedAt)
          from TripLocationUpdate latest
          where latest.trip.id = point.trip.id
        )
      """)
  List<TripLocationUpdate> findLatestByTripIds(@Param("tripIds") List<UUID> tripIds);

  List<TripLocationUpdate> findByTrip_IdAndRecordedAtBetweenOrderByRecordedAtAscReceivedAtAsc(
      UUID tripId, Long fromTime, Long toTime);

  @Query("select point from TripLocationUpdate point where point.trip.id = :tripId "
      + "and (:fromTime is null or point.recordedAt >= :fromTime) "
      + "and (:toTime is null or point.recordedAt <= :toTime) "
      + "order by point.recordedAt asc, point.receivedAt asc")
  Page<TripLocationUpdate> findHistory(@Param("tripId") UUID tripId,
      @Param("fromTime") Long fromTime, @Param("toTime") Long toTime, Pageable pageable);
}
