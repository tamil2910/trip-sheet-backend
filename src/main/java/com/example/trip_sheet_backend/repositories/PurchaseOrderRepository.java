package com.example.trip_sheet_backend.repositories;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.PurchaseOrder;
import com.example.trip_sheet_backend.models.Trip;

public interface PurchaseOrderRepository extends BaseRepository<PurchaseOrder, UUID> {
  boolean existsByTripSummary_IdAndIsDeletedFalse(UUID tripSummaryId);

  List<PurchaseOrder> findByTripSummary_IdAndIsDeletedFalse(UUID tripSummaryId);

  List<PurchaseOrder> findByTenant_IdAndIsDeletedFalseOrderByUpdatedAtDesc(UUID tenantId);

  Optional<PurchaseOrder> findByIdAndTenant_IdAndIsDeletedFalse(UUID id, UUID tenantId);

  List<PurchaseOrder> findByCombinedPurchaseOrder_IdAndIsDeletedFalse(UUID combinedPurchaseOrderId);

  @Query("""
      select count(distinct trip.id) as tripCount,
             coalesce(sum(po.totalAmount), 0) as totalRevenue
      from PurchaseOrder po
      join po.tripSummary summary
      join summary.tripId trip
      where po.supplierVendor.id = :vendorId
        and trip.startDate between :startDate and :endDate
        and po.isDeleted = false
        and summary.isDeleted = false
        and trip.isDeleted = false
        and trip.tripStatus = :tripStatus
        and (:organisationId is null or trip.organisation.id = :organisationId)
        and (:tripVendorId is null or trip.vendor.id = :tripVendorId)
        and (:driverId is null or trip.driver.id = :driverId)
        and (:vehicleId is null or trip.vehicle.id = :vehicleId)
        and po.totalAmount is not null
        and po.status <> :excludedStatus
        and not exists (
          select history.id
          from VendorDelegationHistory history
          where history.trip.id = trip.id
            and history.isDeleted = false
        )
      """)
  NonDelegatedRevenueTotals summarizeNonDelegatedRevenue(
      @Param("vendorId") UUID vendorId,
      @Param("startDate") Long startDate,
      @Param("endDate") Long endDate,
      @Param("tripStatus") Trip.TripStatus tripStatus,
      @Param("organisationId") UUID organisationId,
      @Param("tripVendorId") UUID tripVendorId,
      @Param("driverId") UUID driverId,
      @Param("vehicleId") UUID vehicleId,
      @Param("excludedStatus") PurchaseOrder.PurchaseOrderStatus excludedStatus);

  interface NonDelegatedRevenueTotals {
    Long getTripCount();
    java.math.BigDecimal getTotalRevenue();
  }
}
