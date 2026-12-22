package com.example.trip_sheet_backend.services;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.example.trip_sheet_backend.dtos.TripDtos.TripSosRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSosResolveRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSosResolutionResponseDTO;
import com.example.trip_sheet_backend.models.PeopleTenant;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripSosEvent;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.repositories.TripSosEventRepository;
import com.example.trip_sheet_backend.security.JwtTokenUtil;
import com.example.trip_sheet_backend.services.TripService.TripRealtimePublisher;

@Service
public class TripSosService {
  @org.springframework.beans.factory.annotation.Autowired
  private com.example.trip_sheet_backend.services.TripService.TripMailService tripMail;

    private static final Logger log = LoggerFactory.getLogger(TripSosService.class);
    private static final long DEFAULT_TOKEN_VALIDITY_MS = 180L * 24 * 60 * 60 * 1000;
    private static final long TOKEN_GRACE_PERIOD_MS = 24L * 60 * 60 * 1000;

    private final TripRepository tripRepository;
    private final TripSosEventRepository sosEventRepository;
    private final EmailService emailService;
    private final JwtTokenUtil jwtTokenUtil;
    private final TripRealtimePublisher tripRealtimePublisher;
    private final String sosLinkBaseUrl;

    public TripSosService(
            TripRepository tripRepository,
            TripSosEventRepository sosEventRepository,
            EmailService emailService,
            JwtTokenUtil jwtTokenUtil,
            TripRealtimePublisher tripRealtimePublisher,
            @Value("${app.trip.sos-link-base:http://localhost:4200/sos}") String sosLinkBaseUrl) {
        this.tripRepository = tripRepository;
        this.sosEventRepository = sosEventRepository;
        this.emailService = emailService;
        this.jwtTokenUtil = jwtTokenUtil;
        this.tripRealtimePublisher = tripRealtimePublisher;
        this.sosLinkBaseUrl = sosLinkBaseUrl;
    }

    @Transactional
    public TripSosEvent triggerFromApp(UUID tripId, UUID userId, TripSosRequestDTO request) {
        if (userId == null) {
            throw new IllegalArgumentException("Authenticated user is required");
        }
        Trip trip = findTrip(tripId);
        PeopleTenant passenger = trip.getPassengers().stream()
                .filter(item -> item != null && item.getUserAccount() != null
                        && userId.equals(item.getUserAccount().getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user is not a passenger on this trip"));
        return recordSos(trip, passenger, request, TripSosEvent.TriggerSource.AUTHENTICATED_APP);
    }

    @Transactional
    public TripSosEvent triggerFromEmailLink(UUID tripId, TripSosRequestDTO request) {
        if (request == null || request.getToken() == null || request.getToken().isBlank()) {
            throw new IllegalArgumentException("SOS token is required");
        }
        String token = request.getToken();
        if (!jwtTokenUtil.validateToken(token) || !"trip_sos".equals(jwtTokenUtil.getTokenType(token))) {
            throw new IllegalArgumentException("Invalid or expired SOS token");
        }

        UUID tokenTripId = parseUuid(jwtTokenUtil.getTripIdFromToken(token), "trip_id");
        UUID passengerId = parseUuid(jwtTokenUtil.getPassengerIdFromToken(token), "passenger_id");
        if (!tripId.equals(tokenTripId)) {
            throw new IllegalArgumentException("SOS token does not match this trip");
        }

        Trip trip = findTrip(tripId);
        PeopleTenant passenger = trip.getPassengers().stream()
                .filter(item -> item != null && passengerId.equals(item.getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Passenger does not belong to this trip"));
        return recordSos(trip, passenger, request, TripSosEvent.TriggerSource.EMAIL_LINK);
    }

    @Transactional
    public TripSosResolutionResponseDTO resolveFromAuthenticatedUser(
            UUID tripId,
            UUID userId,
            UUID tenantId,
            String role,
            boolean superAdmin,
            TripSosResolveRequestDTO request) {
        if (userId == null) {
            throw new IllegalArgumentException("Authenticated user is required");
        }
        Trip trip = findTrip(tripId);
        PeopleTenant passenger = findPassengerForUser(trip, userId);
        boolean guest = role != null && "GUEST".equalsIgnoreCase(role);
        if ((guest && passenger == null)
                || (passenger == null && !isTripVisibleToTenant(trip, tenantId) && !superAdmin)) {
            throw new AccessDeniedException("User is not authorized to resolve SOS for this trip");
        }
        return resolveUnresolvedEvents(
                trip,
                userId,
                passenger != null ? passenger.getId() : null,
                TripSosEvent.ResolutionSource.AUTHENTICATED_USER,
                resolveReason(request));
    }

    @Transactional
    public TripSosResolutionResponseDTO resolveFromEmailLink(
            UUID tripId,
            TripSosResolveRequestDTO request) {
        if (request == null || request.getToken() == null || request.getToken().isBlank()) {
            throw new IllegalArgumentException("SOS token is required");
        }
        String token = request.getToken();
        if (!jwtTokenUtil.validateToken(token) || !"trip_sos".equals(jwtTokenUtil.getTokenType(token))) {
            throw new IllegalArgumentException("Invalid or expired SOS token");
        }

        UUID tokenTripId = parseUuid(jwtTokenUtil.getTripIdFromToken(token), "trip_id");
        UUID passengerId = parseUuid(jwtTokenUtil.getPassengerIdFromToken(token), "passenger_id");
        if (!tripId.equals(tokenTripId)) {
            throw new IllegalArgumentException("SOS token does not match this trip");
        }

        Trip trip = findTrip(tripId);
        PeopleTenant passenger = trip.getPassengers().stream()
                .filter(item -> item != null && passengerId.equals(item.getId()))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("Passenger does not belong to this trip"));
        return resolveUnresolvedEvents(
                trip,
                null,
                passenger.getId(),
                TripSosEvent.ResolutionSource.EMAIL_LINK,
                resolveReason(request));
    }

    @Transactional(readOnly = true)
    public void sendAccessLinksForTrip(UUID tripId) {
        Trip trip = findTrip(tripId);
        List<Trip> trips = new ArrayList<>();
        trips.add(trip);
        if (trip.getTripType() == Trip.TripType.MULTI_DAY || trip.getTripType() == Trip.TripType.RECURRING) {
            trips.addAll(tripRepository.findAllByParentTrip_IdAndIsDeletedFalse(tripId));
        }

        List<AccessLinkEmail> emails = new ArrayList<>();
        long now = Instant.now().toEpochMilli();
        for (Trip scheduledTrip : trips) {
            tripMail.notifyTrip(scheduledTrip, com.example.trip_sheet_backend.services.TripService.TripMailService.Notice.SOS);
            if (scheduledTrip.getPassengers() == null) {
                continue;
            }
            Long expiresAt = resolveTokenExpiry(scheduledTrip, now);
            for (PeopleTenant passenger : scheduledTrip.getPassengers()) {
                if (passenger == null || passenger.getId() == null) {
                    continue;
                }
                if (passenger.getEmail() == null || passenger.getEmail().isBlank()) {
                    log.warn("Skipping SOS link for trip {} passenger {} because email is missing",
                            scheduledTrip.getId(), passenger.getId());
                    continue;
                }
                String token = jwtTokenUtil.generateTripSosToken(scheduledTrip.getId(), passenger.getId(), expiresAt);
                String linkBase = sosLinkBaseUrl == null || sosLinkBaseUrl.isBlank()
                        ? "http://localhost:4200/sos"
                        : sosLinkBaseUrl;
                String separator = linkBase.contains("?") ? "&" : "?";
                String link = linkBase + separator + "tripId="
                        + scheduledTrip.getId()
                        + "&token="
                        + URLEncoder.encode(token, StandardCharsets.UTF_8);
                emails.add(new AccessLinkEmail(passenger.getId(), passenger.getEmail(), passenger.getName(),
                        scheduledTrip.getTripCode(), link));
            }
        }

        runAfterCommit(() -> emails.forEach(email -> {
            try {
                emailService.sendTripSosLink(email.email(), email.passengerName(), email.tripCode(), email.link());
            } catch (RuntimeException ex) {
                log.error("Could not send SOS link for trip {} to passenger {}",
                        tripId, email.passengerId(), ex);
            }
        }));
    }

    private TripSosEvent recordSos(
            Trip trip,
            PeopleTenant passenger,
            TripSosRequestDTO request,
            TripSosEvent.TriggerSource source) {
        validateCoordinates(request);
        TripSosEvent event = new TripSosEvent();
        event.setTrip(trip);
        event.setPassenger(passenger);
        event.setTriggeredAt(Instant.now().toEpochMilli());
        event.setLatitude(request.getLatitude());
        event.setLongitude(request.getLongitude());
        event.setTriggerSource(source);
        event.setCreatedBy(passenger.getId().toString());

        if (trip.getTripStatus() != Trip.TripStatus.SOS) {
            trip.setSosPreviousTripStatus(trip.getTripStatus());
            trip.setTripStatus(Trip.TripStatus.SOS);
        }
        tripRepository.save(trip);
        TripSosEvent savedEvent = sosEventRepository.save(event);
        tripRealtimePublisher.publishUpdated(trip);
        return savedEvent;
    }

    private TripSosResolutionResponseDTO resolveUnresolvedEvents(
            Trip trip,
            UUID resolvedByUserId,
            UUID resolvedByPassengerId,
            TripSosEvent.ResolutionSource source,
            String reason) {
        List<TripSosEvent> unresolvedEvents = sosEventRepository
                .findAllByTrip_IdAndResolvedAtIsNullAndIsDeletedFalseOrderByTriggeredAtAsc(trip.getId());
        if (unresolvedEvents.isEmpty() || trip.getTripStatus() != Trip.TripStatus.SOS) {
            throw new IllegalArgumentException("Trip has no unresolved SOS alerts");
        }
        if (trip.getSosPreviousTripStatus() == null) {
            throw new IllegalStateException("Previous trip status is missing for this SOS alert");
        }

        long resolvedAt = Instant.now().toEpochMilli();
        String updatedBy = resolvedByUserId != null
                ? resolvedByUserId.toString()
                : resolvedByPassengerId.toString();
        for (TripSosEvent event : unresolvedEvents) {
            event.setResolvedAt(resolvedAt);
            event.setResolvedByUserId(resolvedByUserId);
            event.setResolvedByPassengerId(resolvedByPassengerId);
            event.setResolutionReason(reason);
            event.setResolutionSource(source);
            event.setUpdatedBy(updatedBy);
        }
        sosEventRepository.saveAll(unresolvedEvents);

        trip.setTripStatus(trip.getSosPreviousTripStatus());
        trip.setSosPreviousTripStatus(null);
        trip.setUpdatedBy(updatedBy);
        tripRepository.save(trip);
        tripRealtimePublisher.publishUpdated(trip);
        return new TripSosResolutionResponseDTO(
                trip.getId(),
                trip.getTripStatus(),
                resolvedAt,
                resolvedByUserId,
                resolvedByPassengerId,
                reason,
                unresolvedEvents.size());
    }

    private PeopleTenant findPassengerForUser(Trip trip, UUID userId) {
        return trip.getPassengers().stream()
                .filter(item -> item != null && item.getUserAccount() != null
                        && userId.equals(item.getUserAccount().getId()))
                .findFirst()
                .orElse(null);
    }

    private boolean isTripVisibleToTenant(Trip trip, UUID tenantId) {
        if (tenantId == null) {
            return false;
        }
        return (trip.getTenant() != null && tenantId.equals(trip.getTenant().getId()))
                || (trip.getOrganisation() != null && tenantId.equals(trip.getOrganisation().getId()))
                || (trip.getVendor() != null && tenantId.equals(trip.getVendor().getId()))
                || (trip.getAssignedByVendor() != null && tenantId.equals(trip.getAssignedByVendor().getId()))
                || (trip.getPreviousVendor() != null && tenantId.equals(trip.getPreviousVendor().getId()))
                || (trip.getClientVendor() != null && tenantId.equals(trip.getClientVendor().getId()));
    }

    private String resolveReason(TripSosResolveRequestDTO request) {
        if (request == null || request.getReason() == null || request.getReason().isBlank()) {
            return null;
        }
        String reason = request.getReason().trim();
        if (reason.length() > 1000) {
            throw new IllegalArgumentException("Resolution reason cannot exceed 1000 characters");
        }
        return reason;
    }

    private Trip findTrip(UUID tripId) {
        if (tripId == null) {
            throw new IllegalArgumentException("Trip ID is required");
        }
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));
        if (Boolean.TRUE.equals(trip.getIsDeleted())) {
            throw new IllegalArgumentException("Trip not found");
        }
        return trip;
    }

    private void validateCoordinates(TripSosRequestDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("SOS request is required");
        }
        Double latitude = request.getLatitude();
        Double longitude = request.getLongitude();
        if ((latitude == null) != (longitude == null)) {
            throw new IllegalArgumentException("Latitude and longitude must be provided together");
        }
        if (latitude != null && (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180)) {
            throw new IllegalArgumentException("Latitude or longitude is out of range");
        }
    }

    private Long resolveTokenExpiry(Trip trip, long now) {
        if (trip.getEndDate() != null && trip.getEndDate() > now) {
            return trip.getEndDate() + TOKEN_GRACE_PERIOD_MS;
        }
        return now + DEFAULT_TOKEN_VALIDITY_MS;
    }

    private UUID parseUuid(String value, String claimName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(claimName + " is missing from SOS token");
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid " + claimName + " in SOS token");
        }
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private record AccessLinkEmail(
            UUID passengerId,
            String email,
            String passengerName,
            String tripCode,
            String link) {
    }
}
