package com.example.trip_sheet_backend.dtos.TripDtos;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TripSosRequestDTO {
    private String token;
    private Double latitude;
    private Double longitude;
}
