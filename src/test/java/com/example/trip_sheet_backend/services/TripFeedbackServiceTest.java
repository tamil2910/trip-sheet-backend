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

import com.example.trip_sheet_backend.dtos.TripDtos.TripFeedbackRequestDTO;
import com.example.trip_sheet_backend.models.PeopleTenant;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripFeedback;
import com.example.trip_sheet_backend.repositories.PeopleTenantRepository;
import com.example.trip_sheet_backend.repositories.TripFeedbackRepository;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.security.JwtTokenUtil;

class TripFeedbackServiceTest {

    private TripRepository tripRepository;
    private PeopleTenantRepository peopleTenantRepository;
    private TripFeedbackRepository tripFeedbackRepository;
    private JwtTokenUtil jwtTokenUtil;
    private TripFeedbackService service;
    private Trip trip;
    private PeopleTenant passenger;

    @BeforeEach
    void setUp() {
        tripRepository = mock(TripRepository.class);
        peopleTenantRepository = mock(PeopleTenantRepository.class);
        tripFeedbackRepository = mock(TripFeedbackRepository.class);
        jwtTokenUtil = new JwtTokenUtil("01234567890123456789012345678901");
        service = new TripFeedbackService(
                tripRepository,
                peopleTenantRepository,
                tripFeedbackRepository,
                mock(EmailService.class),
                jwtTokenUtil,
                "http://localhost:4200/feedback");

        trip = new Trip();
        trip.setId(UUID.randomUUID());
        passenger = new PeopleTenant();
        passenger.setId(UUID.randomUUID());
        trip.setPassengers(List.of(passenger));

        when(tripRepository.findById(trip.getId())).thenReturn(Optional.of(trip));
        when(peopleTenantRepository.findById(passenger.getId())).thenReturn(Optional.of(passenger));
        when(tripFeedbackRepository.save(any(TripFeedback.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void savesNewFeedbackFormAndAllowsTripsWithoutTenantSnapshots() {
        String token = jwtTokenUtil.generateTripFeedbackToken(
                trip.getId(), passenger.getId(), null, null, null);
        TripFeedbackRequestDTO request = new TripFeedbackRequestDTO();
        request.setOverallExperienceRating(5);
        request.setDriverProfessionalismRating(4);
        request.setVehicleCleanlinessRating(3);
        request.setPunctualityRating(5);
        request.setRecommendation("Maybe");
        request.setSuggestions("Optional feedback");
        when(tripFeedbackRepository.existsByTrip_IdAndPassenger_Id(trip.getId(), passenger.getId()))
                .thenReturn(false);

        Optional<TripFeedback> result = service.submitFeedback(token, request);

        TripFeedback saved = result.orElseThrow();
        assertEquals(5, saved.getOverallExperienceRating());
        assertEquals(4, saved.getDriverProfessionalismRating());
        assertEquals(3, saved.getVehicleCleanlinessRating());
        assertEquals(5, saved.getPunctualityRating());
        assertEquals("MAYBE", saved.getRecommendation());
        assertEquals("Optional feedback", saved.getSuggestions());
        assertEquals(passenger, saved.getPassenger());
        assertNull(saved.getExecutedVendorId());
        assertNull(saved.getOrganisationId());
        verify(tripFeedbackRepository).save(saved);
    }

    @Test
    void rejectsTokensIssuedForOtherPurposes() {
        String token = jwtTokenUtil.generateTripSosToken(
                trip.getId(), passenger.getId(), System.currentTimeMillis() + 60_000);

        assertThrows(RuntimeException.class,
                () -> service.submitFeedback(token, new TripFeedbackRequestDTO()));

        verifyNoInteractions(tripRepository, peopleTenantRepository, tripFeedbackRepository);
    }
}
