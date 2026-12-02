package com.example.trip_sheet_backend.dtos.TripDtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TripFeedbackRequestDTO {

    @NotNull
    @Min(1)
    @Max(5)
    private Integer overallExperienceRating;

    @NotNull
    @Min(1)
    @Max(5)
    private Integer driverProfessionalismRating;

    @NotNull
    @Min(1)
    @Max(5)
    private Integer vehicleCleanlinessRating;

    @NotNull
    @Min(1)
    @Max(5)
    private Integer punctualityRating;

    @NotBlank
    @Pattern(regexp = "(?i)(YES|MAYBE|NO)")
    private String recommendation;

    @Size(max = 2000)
    private String suggestions;
}