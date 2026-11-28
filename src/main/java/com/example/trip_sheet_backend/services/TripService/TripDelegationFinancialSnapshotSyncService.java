package com.example.trip_sheet_backend.services.TripService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.trip_sheet_backend.models.PurchaseOrder;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot.CalculationStatus;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository;

@Service
public class TripDelegationFinancialSnapshotSyncService {

  private final TripDelegationFinancialSnapshotRepository repository;

  public TripDelegationFinancialSnapshotSyncService(
      TripDelegationFinancialSnapshotRepository repository) {
    this.repository = repository;
  }

  @Transactional(rollbackFor = Exception.class)
  public void refreshForPurchaseOrder(PurchaseOrder purchaseOrder) {
    if (purchaseOrder == null || purchaseOrder.getId() == null) {
      return;
    }

    UUID purchaseOrderId = purchaseOrder.getId();
    Map<UUID, TripDelegationFinancialSnapshot> affected = new LinkedHashMap<>();
    repository.findByReceivablePurchaseOrder_IdAndIsDeletedFalse(purchaseOrderId)
        .forEach(snapshot -> affected.put(snapshot.getId(), snapshot));
    repository.findByPayablePurchaseOrder_IdAndIsDeletedFalse(purchaseOrderId)
        .forEach(snapshot -> affected.put(snapshot.getId(), snapshot));

    for (TripDelegationFinancialSnapshot snapshot : affected.values()) {
      if (snapshot.getCalculationStatus() == CalculationStatus.PENDING_COMPLETION) {
        continue;
      }

      PurchaseOrder receivableOrder = snapshot.getReceivablePurchaseOrder();
      PurchaseOrder payableOrder = snapshot.getPayablePurchaseOrder();
      if (receivableOrder == null || payableOrder == null
          || receivableOrder.getTotalAmount() == null || payableOrder.getTotalAmount() == null) {
        markUnavailable(snapshot, "A referenced purchase order has no total amount");
      } else {
        BigDecimal receivable = currency(receivableOrder.getTotalAmount());
        BigDecimal payable = currency(payableOrder.getTotalAmount());
        snapshot.setReceivableAmount(receivable);
        snapshot.setPayableAmount(payable);
        snapshot.setRetainedAmount(currency(receivable.subtract(payable)));
        snapshot.setCalculationStatus(CalculationStatus.CALCULATED);
        snapshot.setCalculationNote(null);
        snapshot.setCalculatedAt(System.currentTimeMillis());
      }
    }

    repository.saveAll(affected.values());
  }

  @Transactional(rollbackFor = Exception.class)
  public void markPurchaseOrderDeleted(PurchaseOrder purchaseOrder) {
    if (purchaseOrder == null || purchaseOrder.getId() == null) {
      return;
    }

    UUID purchaseOrderId = purchaseOrder.getId();
    Map<UUID, TripDelegationFinancialSnapshot> affected = new LinkedHashMap<>();
    repository.findByReceivablePurchaseOrder_IdAndIsDeletedFalse(purchaseOrderId)
        .forEach(snapshot -> affected.put(snapshot.getId(), snapshot));
    repository.findByPayablePurchaseOrder_IdAndIsDeletedFalse(purchaseOrderId)
        .forEach(snapshot -> affected.put(snapshot.getId(), snapshot));

    for (TripDelegationFinancialSnapshot snapshot : affected.values()) {
      markUnavailable(snapshot, "A referenced purchase order was deleted");
      snapshot.setReceivablePurchaseOrder(null);
      snapshot.setPayablePurchaseOrder(null);
    }
    repository.saveAll(affected.values());
  }

  private void markUnavailable(TripDelegationFinancialSnapshot snapshot, String note) {
    snapshot.setCalculationStatus(CalculationStatus.RATE_UNAVAILABLE);
    snapshot.setCalculationNote(note);
    snapshot.setReceivableAmount(null);
    snapshot.setPayableAmount(null);
    snapshot.setRetainedAmount(null);
    snapshot.setCalculatedAt(null);
  }

  private BigDecimal currency(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.HALF_UP);
  }
}
