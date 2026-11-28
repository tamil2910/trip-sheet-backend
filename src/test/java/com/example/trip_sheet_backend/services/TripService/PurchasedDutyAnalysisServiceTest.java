package com.example.trip_sheet_backend.services.TripService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot.CalculationStatus;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository.PurchasedDutyTotals;

class PurchasedDutyAnalysisServiceTest {

  @Test
  void getAnalysisAggregatesCalculatedDelegationsAndReturnsAverageRetainedAmount() {
    TripDelegationFinancialSnapshotRepository repository =
        mock(TripDelegationFinancialSnapshotRepository.class);
    PurchasedDutyTotals totals = mock(PurchasedDutyTotals.class);
    UUID vendorId = UUID.randomUUID();
    PageRequest pageable = PageRequest.of(0, 20);

    when(repository.findByReportingVendor_IdAndTripStartDateBetweenAndCalculationStatusAndIsDeletedFalseOrderByTripStartDateDesc(
        vendorId, 100L, 200L, CalculationStatus.CALCULATED, pageable))
        .thenReturn(new PageImpl<>(List.of(), pageable, 2));
    when(repository.summarize(vendorId, 100L, 200L, CalculationStatus.CALCULATED)).thenReturn(totals);
    when(totals.getDutyCount()).thenReturn(2L);
    when(totals.getTotalReceivable()).thenReturn(new BigDecimal("3200.00"));
    when(totals.getTotalPayable()).thenReturn(new BigDecimal("2400.00"));
    when(totals.getTotalRetained()).thenReturn(new BigDecimal("800.00"));

    var response = new PurchasedDutyAnalysisService(repository)
        .getAnalysis(vendorId, 100L, 200L, 0, 20);

    assertEquals(new BigDecimal("3200.00"), response.summary().totalReceivable());
    assertEquals(new BigDecimal("2400.00"), response.summary().totalPayable());
    assertEquals(new BigDecimal("800.00"), response.summary().totalRetained());
    assertEquals(new BigDecimal("400.00"), response.summary().averageRetainedPerDuty());
  }

  @Test
  void getAnalysisRejectsAnInvertedDateRange() {
    TripDelegationFinancialSnapshotRepository repository =
        mock(TripDelegationFinancialSnapshotRepository.class);

    assertThrows(IllegalArgumentException.class,
        () -> new PurchasedDutyAnalysisService(repository)
            .getAnalysis(UUID.randomUUID(), 200L, 100L, 0, 20));
  }
}
