package com.example.trip_sheet_backend.models;

import com.example.trip_sheet_backend.common.models.BaseModel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "trip_attentions",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_trip_attention_trip_reason",
        columnNames = {"trip_id", "reason"}
    )
)
@Getter
@Setter
@NoArgsConstructor
public class TripAttention extends BaseModel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 50)
    private Reason reason;

    public enum Reason {
        DRIVER_OR_VEHICLE_NOT_ALLOCATED,
        TRIP_NOT_DISPATCHED,
        DRIVER_ETA_AFTER_PICKUP
    }
}
