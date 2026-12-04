package com.example.trip_sheet_backend.dtos.TripDtos;

import java.util.List;

import com.example.trip_sheet_backend.models.TripAttention;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class TripAttentionResponseDTO {
    private TripResponseDTO trip;
    private List<TripAttention.Reason> reasons;
}
