package com.example.trip_sheet_backend.services.TripService;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripAttention;
import com.example.trip_sheet_backend.models.TripLocationUpdate;
import com.example.trip_sheet_backend.models.TripStop;
import com.example.trip_sheet_backend.repositories.TripAttentionRepository;
import com.example.trip_sheet_backend.repositories.TripLocationUpdateRepository;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.services.PassengerGeocodingService.GeoPoint;
import com.example.trip_sheet_backend.services.PassengerRouteEstimateService;

@Service
public class TripAttentionService {
    private static final long FIVE_HOURS_SECONDS = 5 * 60 * 60;
    private static final long ONE_HOUR_SECONDS = 60 * 60;
    private static final long GPS_MAX_AGE_MILLIS = 10 * 60 * 1000;

    private final TripRepository tripRepository;
    private final TripAttentionRepository attentionRepository;
    private final TripLocationUpdateRepository locationRepository;
    private final PassengerRouteEstimateService routeEstimateService;
    private final TripRealtimePublisher realtimePublisher;

    public TripAttentionService(
            TripRepository tripRepository,
            TripAttentionRepository attentionRepository,
            TripLocationUpdateRepository locationRepository,
            PassengerRouteEstimateService routeEstimateService,
            TripRealtimePublisher realtimePublisher) {
        this.tripRepository = tripRepository;
        this.attentionRepository = attentionRepository;
        this.locationRepository = locationRepository;
        this.routeEstimateService = routeEstimateService;
        this.realtimePublisher = realtimePublisher;
    }

    public List<TripAttentionResult> check(UUID tenantId, long fromDate, long toDate) {
        if (fromDate > toDate) {
            throw new IllegalArgumentException("fromDate must be less than or equal to toDate");
        }

        List<Trip> trips = tripRepository.findAttentionCandidates(tenantId, fromDate, toDate);
        if (trips.isEmpty()) {
            return List.of();
        }

        List<UUID> tripIds = trips.stream().map(Trip::getId).toList();
        Map<UUID, TripLocationUpdate> latestLocations = locationRepository
                .findLatestByTripIds(tripIds)
                .stream()
                .collect(Collectors.toMap(
                        point -> point.getTrip().getId(),
                        Function.identity(),
                        (first, second) -> first));
        Map<UUID, List<TripAttention>> existingByTrip = attentionRepository
                .findAllByTrip_IdIn(tripIds)
                .stream()
                .collect(Collectors.groupingBy(attention -> attention.getTrip().getId()));

        long nowSeconds = Instant.now().getEpochSecond();
        long nowMillis = System.currentTimeMillis();
        Map<UUID, Set<TripAttention.Reason>> reasonsByTrip = new HashMap<>();
        for (Trip trip : trips) {
            reasonsByTrip.put(
                    trip.getId(),
                    determineReasons(trip, latestLocations.get(trip.getId()), nowSeconds, nowMillis));
        }

        List<TripAttentionResult> results = new ArrayList<>();

        for (Trip trip : trips) {
            Set<TripAttention.Reason> reasons = reasonsByTrip.get(trip.getId());
            List<TripAttention> existing = existingByTrip.getOrDefault(trip.getId(), List.of());
            Set<TripAttention.Reason> existingReasons = existing.stream()
                    .map(TripAttention::getReason)
                    .collect(Collectors.toSet());

            if (!existingReasons.equals(reasons)) {
                attentionRepository.deleteAll(existing);
                if (!reasons.isEmpty()) {
                    List<TripAttention> replacements = reasons.stream().map(reason -> {
                        TripAttention attention = new TripAttention();
                        attention.setTrip(trip);
                        attention.setReason(reason);
                        return attention;
                    }).toList();
                    attentionRepository.saveAll(replacements);
                }
                realtimePublisher.publishUpdatedByTripId(trip.getId());
            }

            if (!reasons.isEmpty()) {
                results.add(new TripAttentionResult(
                        trip,
                        reasons.stream().sorted().toList()));
            }
        }

        return results;
    }

    public Map<UUID, List<TripAttention.Reason>> currentReasons(Collection<UUID> tripIds) {
        if (tripIds == null || tripIds.isEmpty()) {
            return Map.of();
        }
        return attentionRepository.findAllByTrip_IdIn(tripIds).stream()
                .collect(Collectors.groupingBy(
                        attention -> attention.getTrip().getId(),
                        Collectors.mapping(
                                TripAttention::getReason,
                                Collectors.collectingAndThen(Collectors.toList(), reasons -> reasons.stream()
                                        .sorted()
                                        .toList()))));
    }

    @Transactional
    public void clearResolvedReasons(Trip trip) {
        if (trip == null || trip.getId() == null) {
            return;
        }
        Trip.TripStatus status = effectiveStatus(trip);
        if (isActiveOrTerminal(status)) {
            attentionRepository.deleteByTrip_Id(trip.getId());
            return;
        }

        EnumSet<TripAttention.Reason> resolved = EnumSet.noneOf(TripAttention.Reason.class);
        if (trip.getDriver() != null && trip.getVehicle() != null) {
            resolved.add(TripAttention.Reason.DRIVER_OR_VEHICLE_NOT_ALLOCATED);
        }
        if (isDispatched(status)) {
            resolved.add(TripAttention.Reason.TRIP_NOT_DISPATCHED);
        }
        if (!resolved.isEmpty()) {
            attentionRepository.deleteByTrip_IdAndReasonIn(trip.getId(), resolved);
        }
    }

    private Set<TripAttention.Reason> determineReasons(
            Trip trip, TripLocationUpdate latestLocation, long nowSeconds, long nowMillis) {
        Set<TripAttention.Reason> reasons = new HashSet<>();
        Trip.TripStatus status = effectiveStatus(trip);
        if (isActiveOrTerminal(status)) {
            return reasons;
        }

        Long pickupAt = pickupEpochSeconds(trip);
        if (pickupAt == null) {
            return reasons;
        }

        long secondsUntilPickup = pickupAt - nowSeconds;
        if (secondsUntilPickup <= FIVE_HOURS_SECONDS
                && (trip.getDriver() == null || trip.getVehicle() == null)) {
            reasons.add(TripAttention.Reason.DRIVER_OR_VEHICLE_NOT_ALLOCATED);
        }

        if (secondsUntilPickup >= 0
                && secondsUntilPickup <= ONE_HOUR_SECONDS
                && !isDispatched(status)) {
            reasons.add(TripAttention.Reason.TRIP_NOT_DISPATCHED);
        }

        if (status == Trip.TripStatus.DISPATCHED
                && trip.getDriver() != null
                && latestLocation != null
                && latestLocation.getReceivedAt() != null
                && nowMillis - latestLocation.getReceivedAt() >= 0
                && nowMillis - latestLocation.getReceivedAt() <= GPS_MAX_AGE_MILLIS) {
            TripStop pickupStop = pickupStopWithCoordinates(trip);
            if (pickupStop != null) {
                if (secondsUntilPickup <= 0) {
                    reasons.add(TripAttention.Reason.DRIVER_ETA_AFTER_PICKUP);
                } else if (secondsUntilPickup <= FIVE_HOURS_SECONDS) {
                    long etaMinutes = routeEstimateService.estimate(
                            List.of(new GeoPoint(latestLocation.getLatitude(), latestLocation.getLongitude())),
                            new GeoPoint(pickupStop.getLatitude(), pickupStop.getLongitude()))
                            .durationMinutes();
                    if (nowSeconds + etaMinutes * 60 > pickupAt) {
                        reasons.add(TripAttention.Reason.DRIVER_ETA_AFTER_PICKUP);
                    }
                }
            }
        }
        return reasons;
    }

    private Long pickupEpochSeconds(Trip trip) {
        if (trip.getStartDate() == null) {
            return trip.getPickupTime();
        }
        if (trip.getPickupTime() == null) {
            return trip.getStartDate();
        }

        LocalTime pickupTime = Instant.ofEpochSecond(trip.getPickupTime())
                .atZone(ZoneOffset.UTC)
                .toLocalTime();
        return Instant.ofEpochSecond(trip.getStartDate())
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
                .atTime(pickupTime)
                .toEpochSecond(ZoneOffset.UTC);
    }

    private TripStop pickupStopWithCoordinates(Trip trip) {
        if (trip.getStops() == null) {
            return null;
        }
        return trip.getStops().stream()
                .filter(stop -> stop.getStopType() == TripStop.StopType.PICKUP)
                .min(Comparator.comparing(
                        TripStop::getSequenceNumber,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .filter(stop -> stop.getLatitude() != null && stop.getLongitude() != null)
                .orElse(null);
    }

    private Trip.TripStatus effectiveStatus(Trip trip) {
        if (trip.getTripStatus() == Trip.TripStatus.SOS && trip.getSosPreviousTripStatus() != null) {
            return trip.getSosPreviousTripStatus();
        }
        return trip.getTripStatus();
    }

    private boolean isDispatched(Trip.TripStatus status) {
        return status == Trip.TripStatus.DISPATCHED
                || status == Trip.TripStatus.ARRIVED
                || status == Trip.TripStatus.STARTED
                || status == Trip.TripStatus.COMPLETED
                || status == Trip.TripStatus.CLOSED;
    }

    private boolean isActiveOrTerminal(Trip.TripStatus status) {
        return status == Trip.TripStatus.ARRIVED
                || status == Trip.TripStatus.STARTED
                || status == Trip.TripStatus.COMPLETED
                || status == Trip.TripStatus.CLOSED
                || status == Trip.TripStatus.CANCELLED
                || status == Trip.TripStatus.FAILED
                || status == Trip.TripStatus.NO_SHOW
                || status == Trip.TripStatus.EXPIRED
                || status == Trip.TripStatus.VENDOR_CANCELLED;
    }

    public record TripAttentionResult(Trip trip, List<TripAttention.Reason> reasons) {
    }
}
