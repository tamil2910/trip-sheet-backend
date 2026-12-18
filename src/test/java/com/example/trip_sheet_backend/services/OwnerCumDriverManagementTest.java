package com.example.trip_sheet_backend.services;

import com.example.trip_sheet_backend.dtos.OwnerCumDriverRequest.*;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleCreateOrLinkResponseDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleInfoDto.TypeFuel;
import com.example.trip_sheet_backend.dtos.VendorPartnerRateCardDtos.VendorPartnerRateCardBulkCreateRequestDTO;
import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.models.ratecardpackage.*;
import com.example.trip_sheet_backend.repositories.*;
import com.example.trip_sheet_backend.services.VehicleService.VehicleService;
import com.example.trip_sheet_backend.services.VendorPartnerRateCardService.VendorPartnerRateCardService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.data.domain.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OwnerCumDriverManagementTest {
  final OwnerCumDriverRepository owners = mock();
  final RateCardPackageRepository packages = mock();
  final DriverTenantMappingRepository people = mock();
  final VehicleTenantMappingRepository cars = mock();
  final VehicleDriverMappingRepository pairs = mock();
  final TripRepository trips = mock();
  final VehicleService vehicles = mock();
  final DutyTypeRepository duties = mock();
  final TenantRepository tenants = mock();
  final VendorPartnerRepository partners = mock();
  final SupplierDriverVehiclesRepository resources = mock();
  final VendorPartnerRateCardService pricing = mock();
  final OwnerPartnerConversion conversion = new OwnerPartnerConversion(tenants, partners, resources,
      mock(VendorPartnerRateCardRepository.class), pricing);
  final OwnerCumDriverService creation = new OwnerCumDriverService(null, vehicles, null, people, owners, duties, packages);
  final OwnerCumDriverManagement service = new OwnerCumDriverManagement(owners, packages, people, cars, pairs,
      trips, mock(UserAccountRepository.class), vehicles, creation, conversion);
  final MockHttpServletRequest request = new MockHttpServletRequest();
  final UUID id = UUID.randomUUID(), actor = UUID.randomUUID();
  final Tenant vendor = new Tenant();
  final OwnerCumDriver owner = new OwnerCumDriver();
  final Driver driver = new Driver();
  final Vehicle vehicle = new Vehicle();
  final DriverTenantMapping driverLink = new DriverTenantMapping();
  final VehicleTenantMapping vehicleLink = new VehicleTenantMapping();
  final VehicleDriverMapping assignment = new VehicleDriverMapping();
  final RateCardPackage pkg = new RateCardPackage();
  final DutyType duty = new DutyType();

  @BeforeEach
  void setup() {
    vendor.setId(UUID.randomUUID());
    vendor.setTenantType(Tenant.TenantType.VENDOR);
    request.setAttribute("tenant", vendor);
    request.setAttribute("userId", actor);
    owner.setId(id);
    owner.setTenant(vendor);
    driver.setId(UUID.randomUUID());
    driver.setFullName("Ramesh");
    driver.setAccount(new UserAccount());
    driver.getAccount().setPhone("9876543210");
    driver.setLicenseExpiry(1900000000000L);
    vehicle.setId(UUID.randomUUID());
    vehicle.setVehicleType(new VehicleType());
    vehicle.getVehicleType().setId(UUID.randomUUID());
    vehicle.setFuelType(Vehicle.typeFuel.DIESEL);
    vehicle.setVehicleNumber("KA01AB1234");
    owner.setRegistrationNumber(vehicle.getVehicleNumber());
    owner.setDriver(driver);
    owner.setVehicle(vehicle);
    when(owners.lockOwner(id, vendor.getId())).thenReturn(Optional.of(owner));
    when(owners.findByIdAndTenant_IdAndIsDeletedFalse(id, vendor.getId())).thenReturn(Optional.of(owner));
    when(people.findByTenant_IdAndDriver_Id(vendor.getId(), driver.getId())).thenReturn(Optional.of(driverLink));
    when(cars.findByTenant_IdAndVehicle_Id(vendor.getId(), vehicle.getId())).thenReturn(Optional.of(vehicleLink));
    when(pairs.findByDriverIdAndVehicleIdAndTenantId(driver.getId(), vehicle.getId(), vendor.getId()))
        .thenReturn(Optional.of(assignment));
    when(packages.findOwnerPackage(vendor.getId(), driver.getId(), vehicle.getId())).thenReturn(Optional.of(pkg));
    duty.setId(UUID.randomUUID());
    when(duties.findById(duty.getId())).thenReturn(Optional.of(duty));
    pkg.setName("Ramesh - KA01AB1234");
    creation.replaceRates(pkg, List.of(new Rate(duty.getId(), BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO)), actor);
  }

  @Test
  void listsAndReadsOnlyVendorsOwnRecords() {
    var page = PageRequest.of(0, 10);
    when(owners.search(vendor.getId(), true, "Ram", page)).thenReturn(new PageImpl<>(List.of(owner)));
    assertEquals(id, service.list(true, " Ram ", page, request).getContent().getFirst().ownerCumDriverId());
    assertEquals("Ramesh", service.details(id, request).driverInfo().fullName());
    var other = new Tenant();
    other.setId(UUID.randomUUID());
    other.setTenantType(Tenant.TenantType.VENDOR);
    request.setAttribute("tenant", other);
    assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.details(id, request)).getStatusCode().value());
    assertThrows(ResponseStatusException.class, () -> service.delete(id, request));
    other.setTenantType(Tenant.TenantType.ORGANISATION);
    assertEquals(403, assertThrows(ResponseStatusException.class, () -> service.rates(id, request)).getStatusCode().value());
  }

  @Test
  void updatesProfileAndRenamesPackageWithoutReplacingRates() {
    var person = new DriverInfo("Ramesh Kumar", "9876543210", null, "DL-123", LocalDate.now().plusYears(2), null);
    var car = new VehicleInfo("KA 01 AB 1234", "Etios", vehicle.getVehicleType().getId(), TypeFuel.DIESEL, "Blue");
    var details = service.update(id, new Update(person, car, null), request);
    assertEquals("DL123", details.driverInfo().licenceNumber());
    assertEquals("Blue", details.vehicleInfo().colour());
    assertEquals("Ramesh Kumar - KA01AB1234", details.rateCardPackage().name());
    assertEquals(1, details.rateCardPackage().rateCardItems().size());
    verify(vehicles).updateVehicleByTenant(eq(vendor), eq(vehicle.getId()), any(), eq(actor));
  }

  @Test
  void replacesRatesInPlaceAndRemovesOmittedDuties() {
    var original = pkg.getItems().getFirst();
    var extra = new DutyType();
    extra.setId(UUID.randomUUID());
    when(duties.findById(extra.getId())).thenReturn(Optional.of(extra));
    var changed = new Rate(duty.getId(), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE);
    var added = new Rate(extra.getId(), BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO);
    service.updateRates(id, List.of(changed, added), request);
    assertSame(original, pkg.getItems().getFirst());
    assertEquals(BigDecimal.ONE, original.getBaseFare());
    service.updateRates(id, List.of(added), request);
    assertEquals(List.of(added), service.rates(id, request).rateCardItems());
  }

  @Test
  void deactivatesRestoresAndArchivesWithoutDeletingHistory() {
    assertFalse(service.status(id, false, request).active());
    assertFalse(driverLink.getActive());
    assertFalse(vehicleLink.getActive());
    assertFalse(assignment.getIsActive());
    assertTrue(driverLink.getIsOwnerCumDriver());
    assertTrue(service.status(id, true, request).active());
    assertTrue(assignment.getIsActive());
    service.delete(id, request);
    assertTrue(owner.getIsDeleted());
    assertFalse(driverLink.getIsOwnerCumDriver());
    assertFalse(owner.isActive());
    verifyNoInteractions(packages);
  }

  @Test
  void blocksChangesDuringOpenTrips() {
    when(trips.hasOpenOwnerTrips(any(), any(), any(), any())).thenReturn(true);
    assertThrows(ResponseStatusException.class, () -> service.status(id, false, request));
    assertThrows(ResponseStatusException.class, () -> service.delete(id, request));
    assertTrue(owner.isActive());
  }

  @Test
  void convertsAndWaitsForApprovalBeforeProvisioningSupplierFleet() {
    var supplier = new Tenant();
    supplier.setId(UUID.randomUUID());
    supplier.setTenantType(Tenant.TenantType.VENDOR);
    supplier.setIsActive(true);
    when(tenants.findByIdForUpdate(supplier.getId())).thenReturn(Optional.of(supplier));
    when(partners.saveAndFlush(any())).thenAnswer(call -> {
      VendorPartner link = call.getArgument(0);
      link.setId(UUID.randomUUID());
      link.setContractStatus(VendorPartner.ContractStatus.PENDING_APPROVAL);
      return link;
    });
    var result = service.convert(id, new Conversion(supplier.getId(), "Chennai", 1L, Long.MAX_VALUE, 30), request);
    assertFalse(result.isOwnerCumDriver());
    assertEquals(supplier.getId(), result.partnerVendorId());
    assertFalse(driverLink.getIsOwnerCumDriver());
    assertTrue(owner.getIsDeleted());
    verify(resources, times(2)).save(any());
    var captured = org.mockito.ArgumentCaptor.forClass(VendorPartnerRateCardBulkCreateRequestDTO.class);
    verify(pricing).createRateCards(captured.capture(), eq(vendor), eq(actor));
    assertEquals(BigDecimal.TEN, captured.getValue().getRateCards().getFirst().getBaseFare());
    var fleet = new ConvertedOwnerFleet(owners, people, vehicles);
    var link = owner.getConvertedPartner();
    fleet.activateIfApproved(link, actor);
    verifyNoInteractions(vehicles);
    link.setContractStatus(VendorPartner.ContractStatus.ACTIVE);
    when(owners.findByConvertedPartner_IdAndSupplierLinkedAtIsNull(link.getId())).thenReturn(Optional.of(owner));
    var created = new VehicleCreateOrLinkResponseDto();
    created.setVehicle(vehicle);
    when(vehicles.createOrLinkVehicle(any(), eq(supplier), eq(actor))).thenReturn(created);
    fleet.activateIfApproved(link, actor);
    assertNotNull(owner.getSupplierLinkedAt());
    verify(people).save(argThat(m -> m.getDriver() == driver && m.getTenant() == supplier));
  }
}
