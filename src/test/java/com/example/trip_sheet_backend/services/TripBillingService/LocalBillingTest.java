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

  @Test
  void pricesOwnerSeparatelyAndSkipsRepeatedCompletion() {
    var orders = mock(PurchaseOrderRepository.class);
    var numbers = mock(PurchaseOrderNumberRuleRepository.class);
    var summaries = mock(TripSummaryRepository.class);
    var tenants = mock(TenantRepository.class);
    var trips = mock(TripRepository.class);
    var packages = mock(RateCardPackageRepository.class);
    var service = new TripBillingService(orders, numbers, summaries, tenants, trips, null,
        null, null, null, null, null, packages, null, null);
    var vendor = new Tenant();
    vendor.setId(UUID.randomUUID());
    var trip = new Trip();
    trip.setId(UUID.randomUUID());
    trip.setTripStatus(Trip.TripStatus.COMPLETED);
    trip.setVendor(vendor);
    trip.setDriver(new Driver());
    trip.getDriver().setId(UUID.randomUUID());
    trip.getDriver().setFullName("Ramesh");
    trip.setVehicle(new Vehicle());
    trip.getVehicle().setId(UUID.randomUUID());
    var duty = new DutyType();
    duty.setId(UUID.randomUUID());
    duty.setTypeOfDuty(DutyType.typeDuty.LOCAL);
    trip.setDutyType(duty);
    summary.setTripId(trip);
    summary.setId(UUID.randomUUID());
    summary.setTripExtraKm(10L);
    summary.setTripExtraHr(1L);
    var pkg = new com.example.trip_sheet_backend.models.ratecardpackage.RateCardPackage();
    pkg.setOwnerCumDriver(new OwnerCumDriver());
    pkg.setName("Ramesh - KA01AB1234");
    var rate = new com.example.trip_sheet_backend.models.ratecardpackage.RateCardPackageItem();
    rate.setOwnerDutyType(duty);
    rate.setBaseFare(BigDecimal.valueOf(1500));
    rate.setExtraKmCharges(BigDecimal.valueOf(15));
    rate.setExtraHrCharges(BigDecimal.valueOf(100));
    pkg.getItems().add(rate);
    when(trips.findById(trip.getId())).thenReturn(Optional.of(trip));
    when(summaries.findByTripId_Id(trip.getId())).thenReturn(Optional.of(summary));
    when(packages.findOwnerPackage(vendor.getId(), trip.getDriver().getId(), trip.getVehicle().getId()))
        .thenReturn(Optional.of(pkg));
    when(tenants.findByIdForUpdate(vendor.getId())).thenReturn(Optional.of(vendor));
    when(numbers.findWithLockByVendor_IdAndIsDefaultTrueAndIsDeletedFalse(any()))
        .thenReturn(Optional.of(mock(PurchaseOrderNumberRule.class)));
    var client = new PurchaseOrder();
    when(orders.findByTripSummary_IdAndIsDeletedFalse(summary.getId())).thenReturn(List.of(client));
    service.generateOwnerCumDriverPurchaseOrder(trip.getId());
    var capture = org.mockito.ArgumentCaptor.forClass(PurchaseOrder.class);
    verify(orders).save(capture.capture());
    var po = capture.getValue();
    assertEquals("OWNER_CUM_DRIVER", po.getSupplierType());
    assertEquals("Ramesh", po.getSupplierName());
    assertEquals(vendor, po.getTenant());
    assertEquals(pkg.getName(), po.getRateCardPackageName());
    assertEquals(new BigDecimal("1750.00"), po.getTotalAmount());
    when(orders.findByTripSummary_IdAndIsDeletedFalse(summary.getId())).thenReturn(List.of(client, po));
    service.generateOwnerCumDriverPurchaseOrder(trip.getId());
    verify(orders, times(1)).save(any());
  }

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
