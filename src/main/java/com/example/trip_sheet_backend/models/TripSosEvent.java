package com.example.trip_sheet_backend.models;

import java.util.UUID;

import com.example.trip_sheet_backend.common.models.BaseModel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(
    name = "trip_sos_events",
    indexes = {
        @Index(name = "idx_trip_sos_event_trip_triggered", columnList = "trip_id, triggered_at"),
        @Index(name = "idx_trip_sos_event_passenger", columnList = "passenger_id")
    }
)
public class TripSosEvent extends BaseModel {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "passenger_id", nullable = false)
    private PeopleTenant passenger;

    @Column(name = "triggered_at", nullable = false)
    private Long triggeredAt;

    @Column(name = "resolved_at")
    private Long resolvedAt;

    @Column(name = "resolved_by_user_id")
    private UUID resolvedByUserId;

    @Column(name = "resolved_by_passenger_id")
    private UUID resolvedByPassengerId;

    @Column(name = "resolution_reason", length = 1000)
    private String resolutionReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolution_source")
    private ResolutionSource resolutionSource;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_source", nullable = false)
    private TriggerSource triggerSource;

    public enum TriggerSource {
        AUTHENTICATED_APP,
        EMAIL_LINK
    }

    public enum ResolutionSource {
        AUTHENTICATED_USER,
        EMAIL_LINK
    }
}
