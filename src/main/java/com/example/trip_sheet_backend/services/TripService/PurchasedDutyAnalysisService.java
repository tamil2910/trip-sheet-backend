package com.example.trip_sheet_backend.services.TripService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.trip_sheet_backend.dtos.TripDtos.PurchasedDutyAnalysisResponse;
import com.example.trip_sheet_backend.models.PurchaseOrder;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot.CalculationStatus;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository.PurchasedDutyTotals;

@Service
public class PurchasedDutyAnalysisService {

  private final TripDelegationFinancialSnapshotRepository repository;

  public PurchasedDutyAnalysisService(TripDelegationFinancialSnapshotRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true)
  public PurchasedDutyAnalysisResponse getAnalysis(
      UUID vendorId, Long startDate, Long endDate, int page, int size) {
    if (vendorId == null || startDate == null || endDate == null || startDate > endDate) {
      throw new IllegalArgumentException("A vendor and valid startDate/endDate range are required");
    }
    if (page < 0 || size < 1 || size > 100) {
      throw new IllegalArgumentException("page must be non-negative and size must be between 1 and 100");
    }

    Page<TripDelegationFinancialSnapshot> rows = repository
        .findByReportingVendor_IdAndTripStartDateBetweenAndCalculationStatusAndIsDeletedFalseOrderByTripStartDateDesc(
            vendorId, startDate, endDate, CalculationStatus.CALCULATED,
            PageRequest.of(page, size));
    PurchasedDutyTotals totals = repository.summarize(
        vendorId, startDate, endDate, CalculationStatus.CALCULATED);

    long dutyCount = totals.getDutyCount() == null ? 0 : totals.getDutyCount();
    BigDecimal totalReceivable = amount(totals.getTotalReceivable());
    BigDecimal totalPayable = amount(totals.getTotalPayable());
    BigDecimal totalRetained = amount(totals.getTotalRetained());
    BigDecimal averageRetained = dutyCount == 0
        ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        : totalRetained.divide(BigDecimal.valueOf(dutyCount), 2, RoundingMode.HALF_UP);

    return new PurchasedDutyAnalysisResponse(
        rows.getContent().stream().map(this::toDuty).toList(),
        new PurchasedDutyAnalysisResponse.Summary(
            dutyCount, totalReceivable, totalPayable, totalRetained, averageRetained, "INR"),
        rows.getNumber(), rows.getSize(), rows.getTotalElements(), rows.getTotalPages());
  }

  private PurchasedDutyAnalysisResponse.Duty toDuty(TripDelegationFinancialSnapshot snapshot) {
    var history = snapshot.getDelegationHistory();
    var trip = history.getTrip();
    var partner = history.getToVendor();
    return new PurchasedDutyAnalysisResponse.Duty(
        trip.getId(),
        trip.getTripCode(),
        snapshot.getTripStartDate(),
        partner.getId(),
        partner.getTenantName(),
        toPurchaseOrderReference(snapshot.getReceivablePurchaseOrder()),
        toPurchaseOrderReference(snapshot.getPayablePurchaseOrder()),
        amount(snapshot.getReceivableAmount()),
        amount(snapshot.getPayableAmount()),
        amount(snapshot.getRetainedAmount()),
        snapshot.getCurrencyCode());
  }

  private PurchasedDutyAnalysisResponse.PurchaseOrderReference toPurchaseOrderReference(
      PurchaseOrder purchaseOrder) {
    return purchaseOrder == null ? null
        : new PurchasedDutyAnalysisResponse.PurchaseOrderReference(
            purchaseOrder.getId(), purchaseOrder.getOrderNumber());
  }

  private BigDecimal amount(BigDecimal value) {
    return value == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : value;
  }
}
