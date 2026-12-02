package com.example.trip_sheet_backend.services.TripService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.example.trip_sheet_backend.models.PurchaseOrder;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot.CalculationStatus;
import com.example.trip_sheet_backend.repositories.PurchaseOrderRepository;
import com.example.trip_sheet_backend.repositories.PurchaseOrderRepository.NonDelegatedRevenueTotals;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository.DelegatedRevenueTotals;

class TripRevenueAnalysisServiceTest {

  @Test
  void getRevenueCombinesNonDelegatedPoTotalsWithDelegatedRetainedEarnings() {
    PurchaseOrderRepository purchaseOrders = mock(PurchaseOrderRepository.class);
    TripDelegationFinancialSnapshotRepository snapshots =
        mock(TripDelegationFinancialSnapshotRepository.class);
    NonDelegatedRevenueTotals nonDelegated = mock(NonDelegatedRevenueTotals.class);
    DelegatedRevenueTotals delegated = mock(DelegatedRevenueTotals.class);
    UUID vendorId = UUID.randomUUID();
    UUID organisationId = UUID.randomUUID();
    UUID tripVendorId = UUID.randomUUID();
    UUID driverId = UUID.randomUUID();
    UUID vehicleId = UUID.randomUUID();

    when(purchaseOrders.summarizeNonDelegatedRevenue(
        vendorId, 100L, 200L, Trip.TripStatus.COMPLETED,
        organisationId, tripVendorId, driverId, vehicleId,
        PurchaseOrder.PurchaseOrderStatus.REJECTED))
        .thenReturn(nonDelegated);
    when(snapshots.summarizeRetainedRevenue(
        vendorId, 100L, 200L, Trip.TripStatus.COMPLETED,
        organisationId, tripVendorId, driverId, vehicleId, CalculationStatus.CALCULATED))
        .thenReturn(delegated);
    when(nonDelegated.getTripCount()).thenReturn(2L);
    when(nonDelegated.getTotalRevenue()).thenReturn(new BigDecimal("3000.00"));
    when(delegated.getTripCount()).thenReturn(1L);
    when(delegated.getTotalRevenue()).thenReturn(new BigDecimal("500.00"));

    var result = new TripRevenueAnalysisService(purchaseOrders, snapshots)
        .getRevenue(vendorId, 100L, 200L, organisationId, tripVendorId, driverId, vehicleId);

    assertEquals(new BigDecimal("3500.00"), result.totalRevenue());
    assertEquals(new BigDecimal("1166.67"), result.averageRevenuePerTrip());
    assertEquals(3L, result.revenueTripCount());
    assertEquals(new BigDecimal("500.00"), result.delegatedRevenue());
    assertEquals(new BigDecimal("3000.00"), result.nonDelegatedRevenue());
  }

  @Test
  void getRevenueRejectsAnInvertedDateRange() {
    assertThrows(IllegalArgumentException.class,
        () -> new TripRevenueAnalysisService(
            mock(PurchaseOrderRepository.class),
            mock(TripDelegationFinancialSnapshotRepository.class))
            .getRevenue(UUID.randomUUID(), 200L, 100L, null, null, null, null));
  }
}
