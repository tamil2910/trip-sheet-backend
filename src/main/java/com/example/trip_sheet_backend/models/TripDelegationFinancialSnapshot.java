package com.example.trip_sheet_backend.models;

import java.math.BigDecimal;

import com.example.trip_sheet_backend.common.models.BaseModel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "trip_delegation_financial_snapshots",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_trip_delegation_financial_history",
        columnNames = "delegation_history_id"),
    indexes = @Index(
        name = "idx_delegation_financial_vendor_date_status",
        columnList = "reporting_vendor_id, trip_start_date, calculation_status, is_deleted"))
@Getter
@Setter
@NoArgsConstructor
public class TripDelegationFinancialSnapshot extends BaseModel {

  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "delegation_history_id", nullable = false, unique = true)
  private VendorDelegationHistory delegationHistory;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "reporting_vendor_id", nullable = false)
  private Tenant reportingVendor;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "receivable_purchase_order_id")
  private PurchaseOrder receivablePurchaseOrder;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "payable_purchase_order_id")
  private PurchaseOrder payablePurchaseOrder;

  private Long tripStartDate;

  @Column(nullable = false, length = 3)
  private String currencyCode = "INR";

  @Lob
  @Column(columnDefinition = "LONGTEXT")
  private String receivableRateSnapshot;

  @Lob
  @Column(columnDefinition = "LONGTEXT")
  private String payableRateSnapshot;

  @Column(precision = 19, scale = 2)
  private BigDecimal receivableAmount;

  @Column(precision = 19, scale = 2)
  private BigDecimal payableAmount;

  @Column(precision = 19, scale = 2)
  private BigDecimal retainedAmount;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private CalculationStatus calculationStatus = CalculationStatus.PENDING_COMPLETION;

  @Column(length = 500)
  private String calculationNote;

  private Long calculatedAt;

  public enum CalculationStatus {
    PENDING_COMPLETION,
    CALCULATED,
    RATE_UNAVAILABLE
  }
}
