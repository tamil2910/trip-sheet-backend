package com.example.trip_sheet_backend.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import com.example.trip_sheet_backend.dtos.DriverDtos.DriverCreateOrLinkResponseDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.*;
import com.example.trip_sheet_backend.dtos.OwnerCumDriverRequest;
import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.models.ratecardpackage.RateCardPackage;
import com.example.trip_sheet_backend.repositories.*;
import com.example.trip_sheet_backend.services.DriverService.DriverService;
import com.example.trip_sheet_backend.services.VehicleDriverService.VehicleDriverServiceImp;
import com.example.trip_sheet_backend.services.VehicleService.VehicleService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OwnerCumDriverServiceTest {
  @Mock DriverService drivers;
  @Mock VehicleService vehicles;
  @Mock VehicleDriverServiceImp mappings;
  @Mock DriverTenantMappingRepository driverTenants;
  @Mock OwnerCumDriverRepository owners;
  @Mock DutyTypeRepository duties;
  @Mock RateCardPackageRepository packages;
  @InjectMocks OwnerCumDriverService service;

  final Tenant vendor = new Tenant();
  final UUID actor = UUID.randomUUID();
  final MockHttpServletRequest request = new MockHttpServletRequest();
  final OwnerCumDriverRequest.Rate rate = new OwnerCumDriverRequest.Rate(
      UUID.randomUUID(), BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO);

  @BeforeEach
  void setup() {
    vendor.setId(UUID.randomUUID());
    vendor.setTenantType(Tenant.TenantType.VENDOR);
    request.setAttribute("tenant", vendor);
    request.setAttribute("createdBy", actor);
  }

  OwnerCumDriverRequest body(OwnerCumDriverRequest.Rate... rates) {
    return new OwnerCumDriverRequest(vendor.getId(), true,
        new OwnerCumDriverRequest.DriverInfo("John Doe", "9876543210", null, "DL-123",
            LocalDate.now().plusYears(1), null),
        new OwnerCumDriverRequest.VehicleInfo("ka 01 ab 1234", "Etios", UUID.randomUUID(),
            VehicleInfoDto.TypeFuel.DIESEL, null), List.of(rates));
  }

  @Test
  void createsOwnedVehicleAndPricedPackage() {
    Driver driver = new Driver();
    driver.setId(UUID.randomUUID());
    driver.setFullName("John Doe");
    Vehicle vehicle = new Vehicle();
    vehicle.setId(UUID.randomUUID());
    vehicle.setVehicleNumber("KA01AB1234");
    var membership = new DriverTenantMapping();
    DutyType duty = new DutyType();
    when(duties.findById(rate.dutyTypeId())).thenReturn(Optional.of(duty));
    when(drivers.createOrLinkDriver(any(), eq(vendor), eq(actor))).thenReturn(
        new DriverCreateOrLinkResponseDto("DRIVER_CREATED", null, false, true, vendor.getId(), null, driver));
    when(vehicles.createOrLinkVehicle(any(), eq(vendor), eq(actor))).thenReturn(
        new VehicleCreateOrLinkResponseDto("VEHICLE_CREATED", null, false, true, vendor.getId(), null, vehicle));
    when(mappings.createOrActivateVehicleDriverMapping(vendor, vehicle.getId(), driver.getId(), actor))
        .thenReturn(new VehicleDriverMapping());
    when(driverTenants.findByTenant_IdAndDriver_Id(vendor.getId(), driver.getId()))
        .thenReturn(Optional.of(membership));
    var response = service.create(body(rate), request);
    assertTrue(membership.getIsOwnerCumDriver());
    assertEquals("John Doe - KA01AB1234", response.rateCardPackage().name());
    var captured = ArgumentCaptor.forClass(RateCardPackage.class);
    verify(packages).saveAndFlush(captured.capture());
    var pkg = captured.getValue();
    verify(owners).save(pkg.getOwnerCumDriver());
    assertSame(vehicle, pkg.getOwnerCumDriver().getVehicle());
    assertSame(driver, pkg.getOwnerCumDriver().getDriver());
    assertTrue(pkg.getIsDefault());
    assertEquals(1, pkg.getItems().size());
    assertSame(duty, pkg.getItems().getFirst().getOwnerDutyType());
    assertEquals(rate.baseFare(), pkg.getItems().getFirst().getBaseFare());
  }

  @Test
  void blocksSecondVehicleBeforeCreation() {
    when(owners.existsByLicenceNumberOrRegistrationNumber("DL123", "KA01AB1234")).thenReturn(true);
    var ex = assertThrows(ResponseStatusException.class, () -> service.create(body(rate), request));
    assertEquals(409, ex.getStatusCode().value());
    verifyNoInteractions(drivers, vehicles, packages);
  }

  @Test
  void rejectsDuplicateDuties() {
    when(duties.findById(rate.dutyTypeId())).thenReturn(Optional.of(new DutyType()));
    var ex = assertThrows(ResponseStatusException.class, () -> service.create(body(rate, rate), request));
    assertEquals(400, ex.getStatusCode().value());
    verifyNoInteractions(drivers, vehicles, packages);
  }

  @Test
  void rejectsOrganisation() {
    vendor.setTenantType(Tenant.TenantType.ORGANISATION);
    var ex = assertThrows(ResponseStatusException.class, () -> service.create(body(rate), request));
    assertEquals(403, ex.getStatusCode().value());
    verifyNoInteractions(drivers, vehicles, packages);
  }
}
