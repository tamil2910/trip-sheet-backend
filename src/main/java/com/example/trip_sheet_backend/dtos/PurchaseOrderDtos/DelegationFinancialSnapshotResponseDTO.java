package com.example.trip_sheet_backend.dtos.PurchaseOrderDtos;

import java.math.BigDecimal;
import java.util.UUID;

import com.example.trip_sheet_backend.models.PurchaseOrder;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot;

public record DelegationFinancialSnapshotResponseDTO(
    UUID id,
    UUID delegationHistoryId,
    UUID tripId,
    UUID reportingVendorId,
    UUID partnerVendorId,
    String partnerVendorName,
    Long tripStartDate,
    String currencyCode,
    BigDecimal receivableAmount,
    BigDecimal payableAmount,
    BigDecimal retainedAmount,
    String calculationStatus,
    String calculationNote,
    Long calculatedAt,
    PurchaseOrderReference receivablePurchaseOrder,
    PurchaseOrderReference payablePurchaseOrder) {

  public static DelegationFinancialSnapshotResponseDTO fromEntity(
      TripDelegationFinancialSnapshot snapshot) {
    var history = snapshot.getDelegationHistory();
    var partner = history == null ? null : history.getToVendor();
    var trip = history == null ? null : history.getTrip();
    return new DelegationFinancialSnapshotResponseDTO(
        snapshot.getId(),
        history == null ? null : history.getId(),
        trip == null ? null : trip.getId(),
        snapshot.getReportingVendor() == null ? null : snapshot.getReportingVendor().getId(),
        partner == null ? null : partner.getId(),
        partner == null ? null : partner.getTenantName(),
        snapshot.getTripStartDate(),
        snapshot.getCurrencyCode(),
        snapshot.getReceivableAmount(),
        snapshot.getPayableAmount(),
        snapshot.getRetainedAmount(),
        snapshot.getCalculationStatus() == null ? null : snapshot.getCalculationStatus().name(),
        snapshot.getCalculationNote(),
        snapshot.getCalculatedAt(),
        reference(snapshot.getReceivablePurchaseOrder()),
        reference(snapshot.getPayablePurchaseOrder()));
  }

  private static PurchaseOrderReference reference(PurchaseOrder order) {
    return order == null ? null : new PurchaseOrderReference(order.getId(), order.getOrderNumber());
  }

  public record PurchaseOrderReference(UUID id, String orderNumber) {
  }
}
