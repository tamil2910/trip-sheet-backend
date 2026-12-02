package com.example.trip_sheet_backend.dtos.TripDtos;

import java.util.UUID;

import com.example.trip_sheet_backend.models.TripFeedback;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TripFeedbackResponseDTO {

    private UUID id;
    private UUID tripId;
    private UUID passengerId;
    private Integer driverBehaviourRating;
    private Integer driverCleanlinessRating;
    private Integer vehicleConditionRating;
    private Integer vehicleCleanlinessRating;
    private Integer overallExperienceRating;
    private Integer driverProfessionalismRating;
    private Integer punctualityRating;
    private String recommendation;
    private String suggestions;
    private UUID executedVendorId;
    private UUID originVendorId;
    private UUID organisationId;
    private Long createdAt;

    public static TripFeedbackResponseDTO fromEntity(TripFeedback feedback) {
        if (feedback == null) {
            return null;
        }

        TripFeedbackResponseDTO response = new TripFeedbackResponseDTO();
        response.setId(feedback.getId());
        response.setTripId(feedback.getTrip() != null ? feedback.getTrip().getId() : null);
        response.setPassengerId(feedback.getPassenger() != null ? feedback.getPassenger().getId() : null);
        response.setDriverBehaviourRating(feedback.getDriverBehaviourRating());
        response.setDriverCleanlinessRating(feedback.getDriverCleanlinessRating());
        response.setVehicleConditionRating(feedback.getVehicleConditionRating());
        response.setVehicleCleanlinessRating(feedback.getVehicleCleanlinessRating());
        response.setOverallExperienceRating(feedback.getOverallExperienceRating());
        response.setDriverProfessionalismRating(feedback.getDriverProfessionalismRating());
        response.setPunctualityRating(feedback.getPunctualityRating());
        response.setRecommendation(feedback.getRecommendation());
        response.setSuggestions(feedback.getSuggestions());
        response.setExecutedVendorId(feedback.getExecutedVendorId());
        response.setOriginVendorId(feedback.getOriginVendorId());
        response.setOrganisationId(feedback.getOrganisationId());
        response.setCreatedAt(feedback.getCreatedAt());
        return response;
    }
}