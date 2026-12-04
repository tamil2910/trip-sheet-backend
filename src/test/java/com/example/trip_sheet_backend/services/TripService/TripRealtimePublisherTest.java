package com.example.trip_sheet_backend.services.TripService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import com.example.trip_sheet_backend.dtos.TripDtos.TripRealtimeEventDTO;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripAttention;
import com.example.trip_sheet_backend.repositories.TripAttentionRepository;
import com.example.trip_sheet_backend.repositories.TripRepository;

@ExtendWith(MockitoExtension.class)
class TripRealtimePublisherTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @Mock
    private TripRepository tripRepository;

    @Mock
    private TripAttentionRepository attentionRepository;

    @Test
    void publishUpdated_includesAttentionFlagAndReasons() {
        UUID tenantId = UUID.randomUUID();
        UUID tripId = UUID.randomUUID();
        Trip trip = new Trip();
        trip.setId(tripId);
        Tenant tenant = new Tenant();
        tenant.setId(tenantId);
        trip.setTenant(tenant);

        TripAttention attention = new TripAttention();
        attention.setTrip(trip);
        attention.setReason(TripAttention.Reason.TRIP_NOT_DISPATCHED);
        when(attentionRepository.findAllByTrip_IdIn(List.of(tripId))).thenReturn(List.of(attention));

        TripRealtimePublisher publisher = new TripRealtimePublisher(
                messagingTemplate, tripRepository, attentionRepository);
        publisher.publishUpdated(trip);

        ArgumentCaptor<TripRealtimeEventDTO> payload =
                ArgumentCaptor.forClass(TripRealtimeEventDTO.class);
        verify(messagingTemplate).convertAndSend(eq("/topic/trips/" + tenantId), payload.capture());
        assertTrue(payload.getValue().getTrip().getNeedsAttention());
        assertEquals(
                List.of(TripAttention.Reason.TRIP_NOT_DISPATCHED),
                payload.getValue().getTrip().getAttentionReasons());
    }
}
