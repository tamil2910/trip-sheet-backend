package com.example.trip_sheet_backend.dtos.PassengerDtos;

import java.util.UUID;

import com.example.trip_sheet_backend.models.PassengerOrganisationTenantMapping;

public record LinkedPassengerResponseDto(
        UUID userId,
        String username,
        String email,
        String phone,
        Boolean userActive,
        Long linkedAt) {

    public static LinkedPassengerResponseDto fromMapping(PassengerOrganisationTenantMapping mapping) {
        var user = mapping.getUserAccount();
        return new LinkedPassengerResponseDto(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getPhone(),
                user.getIsActive(),
                mapping.getLinkedAt());
    }
}
