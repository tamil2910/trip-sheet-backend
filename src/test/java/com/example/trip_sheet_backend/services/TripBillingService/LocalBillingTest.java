package com.example.trip_sheet_backend.services.TripBillingService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.repositories.*;
import com.fasterxml.jackson.databind.ObjectMapper;

class LocalBillingTest {
  private final TripSummary summary = new TripSummary();
  private final DispatchCenter center = new DispatchCenter();

  @BeforeEach
  void setup() {
    summary.setTripStartKmOdo(100L);
    summary.setTripEndKmOdo(175L);
    summary.setGarageStartTime(1000L);
    summary.setTripStartTime(5401000L);
    summary.setTripEndTime(32401000L);
    summary.setTripStartLat(19.0);
    summary.setTripStartLng(72.9);
    center.setLatitude(19.13);
    center.setLongitude(72.9);
    summary.setDispatchLat(19.02);
    summary.setDispatchLng(72.9);
  }

  private LocalBilling rules(String mode) {
    return new LocalBilling(mode, 5, 10, null, 1, 80, 8);
  }

  @Test
  void packageAppliesAfterGarageLimits() {
    summary.setTripEndKmOdo(165L);
    var usage = new LocalBilling("gtg", null, null, null, null, 80, 8).calculate(summary, center, 50);
    assertEquals(80, usage.km());
    assertEquals(0, usage.extraKm());
    assertEquals(75, rules("fixedlimitgtg").calculate(summary, center, 50).km());
  }

  @Test
  void remoteCenterUsesCapturedPositionThenMaximum() {
    center.setLatitude(12.97);
    center.setLongitude(77.59);
    assertEquals(80, rules("gtg").calculate(summary, center, 50).km());
    assertEquals(78, new LocalBilling("gtg", null, 10, null, 1, 80, 8).calculate(summary, center, 50).km());
    assertEquals(85, rules("maxlimitgtg").calculate(summary, center, 50).km());
    summary.setDispatchLat(12.97);
    summary.setGarageStartTime(summary.getTripStartTime());
    assertEquals(rules("maxlimitgtg").calculate(summary, center, 50),
        rules("fixedlimitgtg").calculate(summary, center, 50));
  }

  @Test
  void bothOrdersUseTheirOwnSnapshotWithoutChangingSummary() throws Exception {
    var orders = mock(PurchaseOrderRepository.class);
    var numbers = mock(PurchaseOrderNumberRuleRepository.class);
    var summaries = mock(TripSummaryRepository.class);
    var tenants = mock(TenantRepository.class);
    var trips = mock(TripRepository.class);
    var history = mock(VendorDelegationHistoryRepository.class);
    var snapshots = mock(TripDelegationFinancialSnapshotRepository.class);
    var service = new TripBillingService(orders, numbers, summaries, tenants, trips, null,
        null, null, null, null, history, null, snapshots, null);
    Trip trip = new Trip();
    trip.setId(UUID.randomUUID());
    trip.setOrganisation(new Tenant());
    trip.setDispatchCenter(center);
    DutyType duty = new DutyType();
    duty.setTypeOfDuty(DutyType.typeDuty.LOCAL);
    trip.setDutyType(duty);
    summary.setTripId(trip);
    summary.setId(UUID.randomUUID());
    summary.setTripDistance(999L);
    VendorDelegationHistory hop = new VendorDelegationHistory();
    hop.setId(UUID.randomUUID());
    hop.setFromVendor(new Tenant());
    hop.setToVendor(new Tenant());
    for (Tenant vendor : List.of(hop.getFromVendor(), hop.getToVendor())) {
      vendor.setId(UUID.randomUUID());
      when(tenants.findByIdForUpdate(vendor.getId())).thenReturn(Optional.of(vendor));
    }
    when(numbers.findWithLockByVendor_IdAndIsDefaultTrueAndIsDeletedFalse(any()))
        .thenReturn(Optional.of(mock(PurchaseOrderNumberRule.class)));
    when(trips.findById(trip.getId())).thenReturn(Optional.of(trip));
    when(summaries.findByTripId_Id(trip.getId())).thenReturn(Optional.of(summary));
    when(history.findByTrip_IdAndIsDeletedFalseOrderByDelegatedAtAscCreatedAtAsc(trip.getId()))
        .thenReturn(List.of(hop));
    var snapshot = new TripDelegationFinancialSnapshot();
    String price = "{\"baseFare\":1000,\"extraKmCharge\":10,\"extraHrCharge\":100,\"localBilling\":";
    var mapper = new ObjectMapper();
    snapshot.setReceivableRateSnapshot(price + mapper.writeValueAsString(rules("gtg")) + "}");
    snapshot.setPayableRateSnapshot(price + mapper.writeValueAsString(rules("ptd")) + "}");
    when(snapshots.findByDelegationHistory_Id(hop.getId())).thenReturn(Optional.of(snapshot));
    when(orders.save(any())).thenAnswer(call -> call.getArgument(0));
    var customer = service.generatePurchaseOrdersForTrip(trip.getId()).getFirst();
    var partner = service.generateDelegatedPurchaseOrdersForTrip(trip.getId()).getFirst();
    assertEquals(85L, customer.getTripDistance());
    assertEquals(new BigDecimal("0.50"), customer.getExtraHrQty());
    assertEquals(new BigDecimal("1100.00"), customer.getTotalAmount());
    assertEquals(75L, partner.getTripDistance());
    assertEquals(new BigDecimal("1000.00"), partner.getTotalAmount());
    assertEquals(999L, summary.getTripDistance());
  }
}
