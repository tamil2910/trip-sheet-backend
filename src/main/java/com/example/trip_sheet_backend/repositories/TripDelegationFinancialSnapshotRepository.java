package com.example.trip_sheet_backend.repositories;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot.CalculationStatus;

public interface TripDelegationFinancialSnapshotRepository
    extends BaseRepository<TripDelegationFinancialSnapshot, UUID> {

  Optional<TripDelegationFinancialSnapshot> findByDelegationHistory_Id(UUID delegationHistoryId);

  java.util.List<TripDelegationFinancialSnapshot> findByReceivablePurchaseOrder_IdAndIsDeletedFalse(UUID purchaseOrderId);

  java.util.List<TripDelegationFinancialSnapshot> findByPayablePurchaseOrder_IdAndIsDeletedFalse(UUID purchaseOrderId);

  @EntityGraph(attributePaths = {
      "delegationHistory",
      "delegationHistory.trip",
      "delegationHistory.toVendor",
      "receivablePurchaseOrder",
      "payablePurchaseOrder"
  })
  List<TripDelegationFinancialSnapshot>
      findByPayablePurchaseOrder_IdInAndReportingVendor_IdAndIsDeletedFalse(
          Collection<UUID> purchaseOrderIds, UUID reportingVendorId);

  @EntityGraph(attributePaths = {
      "delegationHistory",
      "delegationHistory.trip",
      "delegationHistory.toVendor",
      "receivablePurchaseOrder",
      "payablePurchaseOrder"
  })
  Page<TripDelegationFinancialSnapshot>
      findByReportingVendor_IdAndTripStartDateBetweenAndCalculationStatusAndIsDeletedFalseOrderByTripStartDateDesc(
          UUID reportingVendorId, Long startDate, Long endDate, CalculationStatus status, Pageable pageable);

  @Query("""
      select count(s) as dutyCount,
             coalesce(sum(s.receivableAmount), 0) as totalReceivable,
             coalesce(sum(s.payableAmount), 0) as totalPayable,
             coalesce(sum(s.retainedAmount), 0) as totalRetained
      from TripDelegationFinancialSnapshot s
      where s.reportingVendor.id = :vendorId
        and s.tripStartDate between :startDate and :endDate
        and s.calculationStatus = :status
        and s.isDeleted = false
      """)
  PurchasedDutyTotals summarize(
      @Param("vendorId") UUID vendorId,
      @Param("startDate") Long startDate,
      @Param("endDate") Long endDate,
      @Param("status") CalculationStatus status);

  interface PurchasedDutyTotals {
    Long getDutyCount();
    BigDecimal getTotalReceivable();
    BigDecimal getTotalPayable();
    BigDecimal getTotalRetained();
  }
}
