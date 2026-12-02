package com.example.trip_sheet_backend.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.example.trip_sheet_backend.dtos.TripDtos.TripSosRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSosResolveRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSosResolutionResponseDTO;
import com.example.trip_sheet_backend.models.PeopleTenant;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripSosEvent;
import com.example.trip_sheet_backend.models.UserAccount;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.repositories.TripSosEventRepository;
import com.example.trip_sheet_backend.security.JwtTokenUtil;
import com.example.trip_sheet_backend.services.TripService.TripRealtimePublisher;

class TripSosServiceTest {

    private TripRepository tripRepository;
    private TripSosEventRepository sosEventRepository;
    private JwtTokenUtil jwtTokenUtil;
    private TripSosService service;
    private Trip trip;
    private PeopleTenant passenger;

    @BeforeEach
    void setUp() {
        tripRepository = mock(TripRepository.class);
        sosEventRepository = mock(TripSosEventRepository.class);
        jwtTokenUtil = new JwtTokenUtil("01234567890123456789012345678901");
        service = new TripSosService(
                tripRepository,
                sosEventRepository,
                mock(EmailService.class),
                jwtTokenUtil,
                mock(TripRealtimePublisher.class),
                "http://localhost:4200/sos");

        trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setIsDeleted(false);
        passenger = new PeopleTenant();
        passenger.setId(UUID.randomUUID());
        trip.setPassengers(List.of(passenger));
        when(tripRepository.findById(trip.getId())).thenReturn(Optional.of(trip));
        when(sosEventRepository.save(any(TripSosEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void recordsEmailLinkSosWithPassengerAndOptionalCoordinates() {
        String token = jwtTokenUtil.generateTripSosToken(
                trip.getId(), passenger.getId(), System.currentTimeMillis() + 60_000);
        TripSosRequestDTO request = new TripSosRequestDTO();
        request.setToken(token);
        request.setLatitude(12.97);
        request.setLongitude(77.59);

        TripSosEvent event = service.triggerFromEmailLink(trip.getId(), request);

        assertEquals(passenger, event.getPassenger());
        assertEquals(12.97, event.getLatitude());
        assertEquals(77.59, event.getLongitude());
        assertEquals(TripSosEvent.TriggerSource.EMAIL_LINK, event.getTriggerSource());
        assertEquals(Trip.TripStatus.SOS, trip.getTripStatus());
        verify(tripRepository).save(trip);
        verify(sosEventRepository).save(event);
    }

    @Test
    void rejectsAppSosWhenAuthenticatedUserIsNotAssignedToTrip() {
        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID());
        passenger.setUserAccount(new UserAccount());
        passenger.getUserAccount().setId(UUID.randomUUID());

        assertThrows(IllegalArgumentException.class,
                () -> service.triggerFromApp(trip.getId(), user.getId(), new TripSosRequestDTO()));

        verifyNoInteractions(sosEventRepository);
    }

    @Test
    void identifiesAuthenticatedAppPassengerFromUserAccount() {
        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID());
        passenger.setUserAccount(user);
        TripSosRequestDTO request = new TripSosRequestDTO();
        request.setLatitude(12.97);
        request.setLongitude(77.59);
        when(sosEventRepository.save(any(TripSosEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TripSosEvent event = service.triggerFromApp(trip.getId(), user.getId(), request);

        assertEquals(passenger, event.getPassenger());
        assertEquals(TripSosEvent.TriggerSource.AUTHENTICATED_APP, event.getTriggerSource());
        assertEquals(Trip.TripStatus.SOS, trip.getTripStatus());
    }

    @Test
    void rejectsEmailTokenForPassengerNotAssignedToTrip() {
        String token = jwtTokenUtil.generateTripSosToken(
                trip.getId(), UUID.randomUUID(), System.currentTimeMillis() + 60_000);
        TripSosRequestDTO request = new TripSosRequestDTO();
        request.setToken(token);

        assertThrows(IllegalArgumentException.class,
                () -> service.triggerFromEmailLink(trip.getId(), request));

        verifyNoInteractions(sosEventRepository);
    }

    @Test
    void rejectsCoordinatesWhenOnlyOneCoordinateIsProvided() {
        TripSosRequestDTO request = new TripSosRequestDTO();
        request.setLatitude(12.97);

        assertThrows(IllegalArgumentException.class,
                () -> service.triggerFromEmailLink(trip.getId(), withValidToken(request)));

        verifyNoInteractions(sosEventRepository);
    }

    @Test
    void resolvesAllActiveEventsAndRestoresPriorTripStatus() {
        trip.setTripStatus(Trip.TripStatus.STARTED);
        String token = jwtTokenUtil.generateTripSosToken(
                trip.getId(), passenger.getId(), System.currentTimeMillis() + 60_000);
        TripSosRequestDTO triggerRequest = new TripSosRequestDTO();
        triggerRequest.setToken(token);
        TripSosEvent event = service.triggerFromEmailLink(trip.getId(), triggerRequest);
        when(sosEventRepository.findAllByTrip_IdAndResolvedAtIsNullAndIsDeletedFalseOrderByTriggeredAtAsc(
                trip.getId())).thenReturn(List.of(event));

        TripSosResolveRequestDTO resolveRequest = new TripSosResolveRequestDTO();
        resolveRequest.setToken(token);
        resolveRequest.setReason("Passenger is safe");
        TripSosResolutionResponseDTO response = service.resolveFromEmailLink(trip.getId(), resolveRequest);

        assertEquals(Trip.TripStatus.STARTED, trip.getTripStatus());
        assertNull(trip.getSosPreviousTripStatus());
        assertEquals(1, response.resolvedEventCount());
        assertEquals("Passenger is safe", event.getResolutionReason());
        assertEquals(passenger.getId(), event.getResolvedByPassengerId());
        assertEquals(TripSosEvent.ResolutionSource.EMAIL_LINK, event.getResolutionSource());
        assertEquals(TripSosEvent.TriggerSource.EMAIL_LINK, event.getTriggerSource());
    }

    @Test
    void allowsTripTenantToResolveWithOptionalReason() {
        UUID organisationId = UUID.randomUUID();
        trip.setOrganisation(new com.example.trip_sheet_backend.models.Tenant());
        trip.getOrganisation().setId(organisationId);
        trip.setTripStatus(Trip.TripStatus.SOS);
        trip.setSosPreviousTripStatus(Trip.TripStatus.CONFIRMED);
        TripSosEvent event = new TripSosEvent();
        event.setTrip(trip);
        event.setPassenger(passenger);
        event.setTriggeredAt(System.currentTimeMillis());
        when(sosEventRepository.findAllByTrip_IdAndResolvedAtIsNullAndIsDeletedFalseOrderByTriggeredAtAsc(
                trip.getId())).thenReturn(List.of(event));

        UUID actorId = UUID.randomUUID();
        TripSosResolutionResponseDTO response = service.resolveFromAuthenticatedUser(
                trip.getId(), actorId, organisationId, "ADMIN", false, null);

        assertEquals(Trip.TripStatus.CONFIRMED, response.tripStatus());
        assertEquals(actorId, response.resolvedByUserId());
        assertNull(response.resolutionReason());
        assertEquals(actorId, event.getResolvedByUserId());
        assertEquals(TripSosEvent.ResolutionSource.AUTHENTICATED_USER, event.getResolutionSource());
    }

    @Test
    void rejectsTenantWithoutAccessToTripWhenResolving() {
        trip.setTripStatus(Trip.TripStatus.SOS);
        trip.setSosPreviousTripStatus(Trip.TripStatus.CONFIRMED);

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.resolveFromAuthenticatedUser(
                        trip.getId(), UUID.randomUUID(), UUID.randomUUID(), "ADMIN", false, null));

        verifyNoInteractions(sosEventRepository);
    }

    private TripSosRequestDTO withValidToken(TripSosRequestDTO request) {
        request.setToken(jwtTokenUtil.generateTripSosToken(
                trip.getId(), passenger.getId(), System.currentTimeMillis() + 60_000));
        return request;
    }
}
