package com.example.trip_sheet_backend.services.TripService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.trip_sheet_backend.dtos.TripDtos.TripRevenueAnalysisResponse;
import com.example.trip_sheet_backend.models.PurchaseOrder;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot.CalculationStatus;
import com.example.trip_sheet_backend.repositories.PurchaseOrderRepository;
import com.example.trip_sheet_backend.repositories.PurchaseOrderRepository.NonDelegatedRevenueTotals;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository.DelegatedRevenueTotals;

@Service
public class TripRevenueAnalysisService {

  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

  private final PurchaseOrderRepository purchaseOrderRepository;
  private final TripDelegationFinancialSnapshotRepository snapshotRepository;

  public TripRevenueAnalysisService(
      PurchaseOrderRepository purchaseOrderRepository,
      TripDelegationFinancialSnapshotRepository snapshotRepository) {
    this.purchaseOrderRepository = purchaseOrderRepository;
    this.snapshotRepository = snapshotRepository;
  }

  @Transactional(readOnly = true)
  public TripRevenueAnalysisResponse getRevenue(
      UUID reportingVendorId, Long startDate, Long endDate,
      UUID organisationId, UUID vendorId, UUID driverId, UUID vehicleId) {
    if (reportingVendorId == null || startDate == null || endDate == null || startDate > endDate) {
      throw new IllegalArgumentException("A vendor and valid startDate/endDate range are required");
    }

    NonDelegatedRevenueTotals nonDelegated = purchaseOrderRepository.summarizeNonDelegatedRevenue(
        reportingVendorId, startDate, endDate, Trip.TripStatus.COMPLETED,
        organisationId, vendorId, driverId, vehicleId,
        PurchaseOrder.PurchaseOrderStatus.REJECTED);
    DelegatedRevenueTotals delegated = snapshotRepository.summarizeRetainedRevenue(
        reportingVendorId, startDate, endDate, Trip.TripStatus.COMPLETED,
        organisationId, vendorId, driverId, vehicleId, CalculationStatus.CALCULATED);

    long nonDelegatedTripCount = count(nonDelegated == null ? null : nonDelegated.getTripCount());
    long delegatedTripCount = count(delegated == null ? null : delegated.getTripCount());
    long revenueTripCount = nonDelegatedTripCount + delegatedTripCount;
    BigDecimal nonDelegatedRevenue = amount(
        nonDelegated == null ? null : nonDelegated.getTotalRevenue());
    BigDecimal delegatedRevenue = amount(
        delegated == null ? null : delegated.getTotalRevenue());
    BigDecimal totalRevenue = nonDelegatedRevenue.add(delegatedRevenue).setScale(2, RoundingMode.HALF_UP);
    BigDecimal averageRevenuePerTrip = revenueTripCount == 0
        ? ZERO
        : totalRevenue.divide(BigDecimal.valueOf(revenueTripCount), 2, RoundingMode.HALF_UP);

    return new TripRevenueAnalysisResponse(
        totalRevenue,
        averageRevenuePerTrip,
        revenueTripCount,
        delegatedRevenue,
        nonDelegatedRevenue,
        "INR");
  }

  private long count(Long value) {
    return value == null ? 0 : value;
  }

  private BigDecimal amount(BigDecimal value) {
    return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
  }
}
