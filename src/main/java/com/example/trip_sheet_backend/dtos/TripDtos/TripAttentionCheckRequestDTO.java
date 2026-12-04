package com.example.trip_sheet_backend.dtos.TripDtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TripAttentionCheckRequestDTO {
    @NotNull
    @PositiveOrZero
    private Long fromDate;

    @NotNull
    @PositiveOrZero
    private Long toDate;
}
