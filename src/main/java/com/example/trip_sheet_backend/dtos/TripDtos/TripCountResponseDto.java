package com.example.trip_sheet_backend.dtos.TripDtos;

import java.util.UUID;

public class TripCountResponseDto {
    private Long totalTrips;
    private Long completedTrips;
    private UUID tenantId;
    private Long startDate;
    private Long endDate;

    public TripCountResponseDto() {
    }

    public TripCountResponseDto(Long totalTrips, Long completedTrips, UUID tenantId, Long startDate, Long endDate) {
        this.totalTrips = totalTrips;
        this.completedTrips = completedTrips;
        this.tenantId = tenantId;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    // Getters and setters
    public Long getTotalTrips() {
        return totalTrips;
    }

    public void setTotalTrips(Long totalTrips) {
        this.totalTrips = totalTrips;
    }

    public Long getCompletedTrips() {
        return completedTrips;
    }

    public void setCompletedTrips(Long completedTrips) {
        this.completedTrips = completedTrips;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public Long getStartDate() {
        return startDate;
    }

    public void setStartDate(Long startDate) {
        this.startDate = startDate;
    }

    public Long getEndDate() {
        return endDate;
    }

    public void setEndDate(Long endDate) {
        this.endDate = endDate;
    }
}