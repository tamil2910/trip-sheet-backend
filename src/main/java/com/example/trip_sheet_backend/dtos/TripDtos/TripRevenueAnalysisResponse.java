package com.example.trip_sheet_backend.dtos.TripDtos;

import java.math.BigDecimal;

public record TripRevenueAnalysisResponse(
    BigDecimal totalRevenue,
    BigDecimal averageRevenuePerTrip,
    long revenueTripCount,
    BigDecimal delegatedRevenue,
    BigDecimal nonDelegatedRevenue,
    String currencyCode) {
}
