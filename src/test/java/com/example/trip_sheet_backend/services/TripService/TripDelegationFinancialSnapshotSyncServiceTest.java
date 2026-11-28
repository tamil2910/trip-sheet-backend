package com.example.trip_sheet_backend.services.TripService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.example.trip_sheet_backend.models.PurchaseOrder;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot.CalculationStatus;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository;

class TripDelegationFinancialSnapshotSyncServiceTest {

  @Test
  void refreshForPurchaseOrderRecalculatesEveryAmountFromLinkedOrders() {
    TripDelegationFinancialSnapshotRepository repository =
        mock(TripDelegationFinancialSnapshotRepository.class);
    UUID updatedOrderId = UUID.randomUUID();

    PurchaseOrder receivableOrder = new PurchaseOrder();
    receivableOrder.setId(updatedOrderId);
    receivableOrder.setTotalAmount(new BigDecimal("1500.00"));
    PurchaseOrder payableOrder = new PurchaseOrder();
    payableOrder.setId(UUID.randomUUID());
    payableOrder.setTotalAmount(new BigDecimal("1000.00"));

    TripDelegationFinancialSnapshot snapshot = new TripDelegationFinancialSnapshot();
    snapshot.setId(UUID.randomUUID());
    snapshot.setReceivablePurchaseOrder(receivableOrder);
    snapshot.setPayablePurchaseOrder(payableOrder);
    snapshot.setCalculationStatus(CalculationStatus.CALCULATED);
    snapshot.setReceivableAmount(new BigDecimal("1600.00"));
    snapshot.setPayableAmount(new BigDecimal("1200.00"));
    snapshot.setRetainedAmount(new BigDecimal("400.00"));

    when(repository.findByReceivablePurchaseOrder_IdAndIsDeletedFalse(updatedOrderId))
        .thenReturn(List.of(snapshot));

    new TripDelegationFinancialSnapshotSyncService(repository).refreshForPurchaseOrder(receivableOrder);

    assertEquals(new BigDecimal("1500.00"), snapshot.getReceivableAmount());
    assertEquals(new BigDecimal("1000.00"), snapshot.getPayableAmount());
    assertEquals(new BigDecimal("500.00"), snapshot.getRetainedAmount());
    assertEquals(CalculationStatus.CALCULATED, snapshot.getCalculationStatus());
    verify(repository).saveAll(org.mockito.ArgumentMatchers.anyCollection());
  }
}
