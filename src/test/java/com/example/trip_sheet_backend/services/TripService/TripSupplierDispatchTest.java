package com.example.trip_sheet_backend.services.TripService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSupplierAllotRequestDTO;
import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.repositories.*;

class TripSupplierDispatchTest {
  @ParameterizedTest
  @CsvSource({"true,true", "false,true", "true,false", "false,false", "true,", "false,"})
  void dispatchMustBelongToAssigningVendor(boolean associate, Boolean localCenter) {
    var trips = mock(TripRepository.class);
    var tenants = mock(TenantRepository.class);
    var partners = mock(VendorPartnerRepository.class);
    var centers = mock(DispatchCenterRepository.class);
    var drivers = mock(DriverRepository.class);
    var service = new TripServiceImp(trips, tenants, null, null, null, null, drivers,
        mock(VehicleRepository.class), null, null, centers, null, null, mock(VendorDelegationHistoryRepository.class),
        null, null, null, null, null, mock(TripRealtimePublisher.class), null, null);
    ReflectionTestUtils.setField(service, "vendorPartnerRepository", partners);

    Tenant current = vendor();
    Tenant recipient = vendor();
    Trip trip = new Trip();
    trip.setId(UUID.randomUUID());
    trip.setVendor(current);
    trip.setTripStatus(Trip.TripStatus.CREATED);
    var link = new VendorPartner();
    link.setPartnerVendor(recipient);
    link.setIsAssociateSupplier(associate);
    if (!associate) link.setContractStatus(VendorPartner.ContractStatus.ACTIVE);
    var request = new TripSupplierAllotRequestDTO();
    request.setSupplierId(recipient.getId());
    request.setVehicleId(UUID.randomUUID());
    request.setDriverId(UUID.randomUUID());
    var previous = associate ? new DispatchCenter() : null;
    trip.setDispatchCenter(previous);
    if (localCenter != null) request.setDispatchId(UUID.randomUUID());
    try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
      assertTrue(factory.getValidator().validate(request).isEmpty());
    }
    when(trips.findById(trip.getId())).thenReturn(Optional.of(trip));
    when(tenants.findById(recipient.getId())).thenReturn(Optional.of(recipient));
    when(partners.findByPrimaryVendorAndPartnerVendor(current, recipient)).thenReturn(Optional.of(link));
    var selected = new DispatchCenter();
    if (localCenter != null) {
      when(centers.findByIdAndTenant_IdAndIsDeletedFalse(request.getDispatchId(), current.getId()))
          .thenReturn(localCenter ? Optional.of(selected) : Optional.empty());
    }

    if (Boolean.FALSE.equals(localCenter)) {
      var error = assertThrows(RuntimeException.class, () ->
          service.allotTripToSupplier(current, current.getId(), trip.getId(), request, null));
      assertEquals("Dispatch center is not linked to the current vendor", error.getMessage());
      verifyNoInteractions(drivers);
      return;
    }
    var resources = mock(SupplierDriverVehiclesRepository.class);
    ReflectionTestUtils.setField(service, "supplierDriverVehiclesRepository", resources);
    ReflectionTestUtils.setField(service, "tripAttentionService", mock(TripAttentionService.class));
    ReflectionTestUtils.setField(service, "tripMail", mock(TripMailService.class));
    var driver = new Driver();
    driver.setId(request.getDriverId());
    when(drivers.findById(driver.getId())).thenReturn(Optional.of(driver));
    when(resources.existsByPrimaryVendor_IdAndPartnerVendor_IdAndDriver_IdAndTypeAndIsDeletedFalse(
        current.getId(), recipient.getId(), driver.getId(), SupplierDriverVehicles.Type.DRIVER)).thenReturn(true);
    var registration = new SupplierDriverVehicles();
    registration.setId(request.getVehicleId());
    registration.setVehicleNumber("KA01AB1234");
    when(resources.findByIdAndPrimaryVendor_IdAndPartnerVendor_IdAndTypeAndIsDeletedFalse(
        registration.getId(), current.getId(), recipient.getId(), SupplierDriverVehicles.Type.VEHICLE))
        .thenReturn(Optional.of(registration));
    when(trips.save(trip)).thenReturn(trip);
    var saved = service.allotTripToSupplier(current, current.getId(), trip.getId(), request, null);
    assertEquals(Trip.TripStatus.ALLOTTED, saved.getTripStatus());
    assertSame(registration, saved.getSupplierVehicle());
    var dto = com.example.trip_sheet_backend.mappers.TripResponseMapper.toDTO(saved, current.getId());
    assertEquals(registration.getId().toString(), dto.getVehicle().getId());
    assertEquals(registration.getVehicleNumber(), dto.getVehicle().getName());
    saved.setVehicle(null);
    assertFalse(saved.hasAssignedVehicle());
    assertSame(localCenter == null ? previous : selected, saved.getDispatchCenter());
    if (localCenter == null) verifyNoInteractions(centers);
  }

  private Tenant vendor() {
    Tenant tenant = new Tenant();
    tenant.setId(UUID.randomUUID());
    tenant.setTenantType(Tenant.TenantType.VENDOR);
    return tenant;
  }
}
