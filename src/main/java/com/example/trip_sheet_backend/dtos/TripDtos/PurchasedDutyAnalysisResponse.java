package com.example.trip_sheet_backend.dtos.TripDtos;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PurchasedDutyAnalysisResponse(
    List<Duty> data,
    Summary summary,
    int page,
    int size,
    long totalItems,
    int totalPages) {

  public record Duty(
      UUID tripId,
      String tripCode,
      Long tripStartDate,
      UUID partnerVendorId,
      String partnerVendorName,
      PurchaseOrderReference receivablePurchaseOrder,
      PurchaseOrderReference payablePurchaseOrder,
      BigDecimal receivableAmount,
      BigDecimal payableAmount,
      BigDecimal retainedAmount,
      String currencyCode) {
  }

  public record PurchaseOrderReference(UUID id, String orderNumber) {
  }

  public record Summary(
      long dutyCount,
      BigDecimal totalReceivable,
      BigDecimal totalPayable,
      BigDecimal totalRetained,
      BigDecimal averageRetainedPerDuty,
      String currencyCode) {
  }
}
