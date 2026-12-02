package com.example.trip_sheet_backend.dtos.TripDtos;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TripSosResolveRequestDTO {
    private String token;

    @Size(max = 1000)
    private String reason;
}
