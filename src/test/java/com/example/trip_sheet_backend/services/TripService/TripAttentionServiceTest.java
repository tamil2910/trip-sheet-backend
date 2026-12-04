package com.example.trip_sheet_backend.services.TripService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripAttention;
import com.example.trip_sheet_backend.models.TripLocationUpdate;
import com.example.trip_sheet_backend.models.TripStop;
import com.example.trip_sheet_backend.models.Driver;
import com.example.trip_sheet_backend.models.Vehicle;
import com.example.trip_sheet_backend.repositories.TripAttentionRepository;
import com.example.trip_sheet_backend.repositories.TripLocationUpdateRepository;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.services.PassengerRouteEstimateService;
import com.example.trip_sheet_backend.services.TripService.TripRealtimePublisher;

@ExtendWith(MockitoExtension.class)
class TripAttentionServiceTest {

    @Mock
    private TripRepository tripRepository;

    @Mock
    private TripAttentionRepository attentionRepository;

    @Mock
    private TripLocationUpdateRepository locationRepository;

    @Mock
    private PassengerRouteEstimateService routeEstimateService;

    @Mock
    private TripRealtimePublisher realtimePublisher;

    @Test
    void check_marksUnallocatedTripInsideFiveHourWindow() {
        UUID tenantId = UUID.randomUUID();
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setTripStatus(Trip.TripStatus.CREATED);
        trip.setStartDate(Instant.now().getEpochSecond() + 4 * 60 * 60);
        when(tripRepository.findAttentionCandidates(tenantId, 0L, Long.MAX_VALUE))
                .thenReturn(List.of(trip));
        when(locationRepository.findLatestByTripIds(List.of(trip.getId()))).thenReturn(List.of());
        when(attentionRepository.findAllByTrip_IdIn(List.of(trip.getId()))).thenReturn(List.of());

        TripAttentionService service = new TripAttentionService(
                tripRepository, attentionRepository, locationRepository, routeEstimateService, realtimePublisher);

        List<TripAttentionService.TripAttentionResult> results =
                service.check(tenantId, 0L, Long.MAX_VALUE);

        assertEquals(1, results.size());
        assertEquals(List.of(TripAttention.Reason.DRIVER_OR_VEHICLE_NOT_ALLOCATED), results.getFirst().reasons());
        verify(attentionRepository).saveAll(org.mockito.ArgumentMatchers.argThat(attentions -> {
            var iterator = attentions.iterator();
            return iterator.hasNext()
                    && iterator.next().getReason() == TripAttention.Reason.DRIVER_OR_VEHICLE_NOT_ALLOCATED
                    && !iterator.hasNext();
        }));
        verify(realtimePublisher).publishUpdatedByTripId(trip.getId());
    }

    @Test
    void check_clearsAttentionForTripThatHasStarted() {
        UUID tenantId = UUID.randomUUID();
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setTripStatus(Trip.TripStatus.STARTED);
        trip.setStartDate(Instant.now().getEpochSecond());

        TripAttention existing = new TripAttention();
        existing.setTrip(trip);
        existing.setReason(TripAttention.Reason.DRIVER_OR_VEHICLE_NOT_ALLOCATED);

        when(tripRepository.findAttentionCandidates(tenantId, 0L, Long.MAX_VALUE))
                .thenReturn(List.of(trip));
        when(locationRepository.findLatestByTripIds(List.of(trip.getId()))).thenReturn(List.of());
        when(attentionRepository.findAllByTrip_IdIn(List.of(trip.getId()))).thenReturn(List.of(existing));

        TripAttentionService service = new TripAttentionService(
                tripRepository, attentionRepository, locationRepository, routeEstimateService, realtimePublisher);

        List<TripAttentionService.TripAttentionResult> results =
                service.check(tenantId, 0L, Long.MAX_VALUE);

        assertTrue(results.isEmpty());
        verify(attentionRepository).deleteAll(List.of(existing));
    }

    @Test
    void check_marksUndispatchedTripInsideOneHourWindow() {
        UUID tenantId = UUID.randomUUID();
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setTripStatus(Trip.TripStatus.ALLOTTED);
        trip.setStartDate(Instant.now().getEpochSecond() + 30 * 60);
        when(tripRepository.findAttentionCandidates(tenantId, 0L, Long.MAX_VALUE))
                .thenReturn(List.of(trip));
        when(locationRepository.findLatestByTripIds(List.of(trip.getId()))).thenReturn(List.of());
        when(attentionRepository.findAllByTrip_IdIn(List.of(trip.getId()))).thenReturn(List.of());

        TripAttentionService service = new TripAttentionService(
                tripRepository, attentionRepository, locationRepository, routeEstimateService, realtimePublisher);

        List<TripAttentionService.TripAttentionResult> results =
                service.check(tenantId, 0L, Long.MAX_VALUE);

        assertEquals(1, results.size());
        assertTrue(results.getFirst().reasons().contains(TripAttention.Reason.TRIP_NOT_DISPATCHED));
    }

    @Test
    void check_marksDispatchedTripWhenEtaExceedsTimeUntilPickup() {
        UUID tenantId = UUID.randomUUID();
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setTripStatus(Trip.TripStatus.DISPATCHED);
        trip.setDriver(new Driver());
        trip.setVehicle(new Vehicle());
        trip.setStartDate(Instant.now().getEpochSecond() + 30 * 60);
        TripStop pickup = new TripStop();
        pickup.setSequenceNumber(1);
        pickup.setStopType(TripStop.StopType.PICKUP);
        pickup.setLatitude(12.9);
        pickup.setLongitude(77.6);
        trip.getStops().add(pickup);

        TripLocationUpdate location = new TripLocationUpdate();
        location.setTrip(trip);
        location.setLatitude(12.8);
        location.setLongitude(77.5);
        location.setReceivedAt(System.currentTimeMillis());

        when(tripRepository.findAttentionCandidates(tenantId, 0L, Long.MAX_VALUE))
                .thenReturn(List.of(trip));
        when(locationRepository.findLatestByTripIds(List.of(trip.getId()))).thenReturn(List.of(location));
        when(attentionRepository.findAllByTrip_IdIn(List.of(trip.getId()))).thenReturn(List.of());
        when(routeEstimateService.estimate(anyList(), any()))
                .thenReturn(new PassengerRouteEstimateService.RouteEstimate(20, 45, List.of()));

        TripAttentionService service = new TripAttentionService(
                tripRepository, attentionRepository, locationRepository, routeEstimateService, realtimePublisher);

        List<TripAttentionService.TripAttentionResult> results =
                service.check(tenantId, 0L, Long.MAX_VALUE);

        assertEquals(1, results.size());
        assertTrue(results.getFirst().reasons().contains(TripAttention.Reason.DRIVER_ETA_AFTER_PICKUP));
    }
}
