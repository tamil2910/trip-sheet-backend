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
  @CsvSource({"true,true", "false,true", "true,false", "false,false"})
  void dispatchMustBelongToAssigningVendor(boolean associate, boolean localCenter) {
    var trips = mock(TripRepository.class);
    var tenants = mock(TenantRepository.class);
    var partners = mock(VendorPartnerRepository.class);
    var centers = mock(DispatchCenterRepository.class);
    var drivers = mock(DriverRepository.class);
    var service = new TripServiceImp(trips, tenants, null, null, null, null, drivers,
        null, null, null, centers, null, null, null, null, null, null, null, null, null, null, null);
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
    request.setDispatchId(UUID.randomUUID());
    when(trips.findById(trip.getId())).thenReturn(Optional.of(trip));
    when(tenants.findById(recipient.getId())).thenReturn(Optional.of(recipient));
    when(partners.findByPrimaryVendorAndPartnerVendor(current, recipient)).thenReturn(Optional.of(link));
    when(centers.findByIdAndTenant_IdAndIsDeletedFalse(request.getDispatchId(), current.getId()))
        .thenReturn(localCenter ? Optional.of(new DispatchCenter()) : Optional.empty());

    // Stop at the next validation so this test needs no fleet records.
    var error = assertThrows(RuntimeException.class, () ->
        service.allotTripToSupplier(current, current.getId(), trip.getId(), request, null));
    assertEquals(localCenter ? "Driver not found" : "Dispatch center is not linked to the current vendor",
        error.getMessage());
    verify(centers).findByIdAndTenant_IdAndIsDeletedFalse(request.getDispatchId(), current.getId());
  }

  private Tenant vendor() {
    Tenant tenant = new Tenant();
    tenant.setId(UUID.randomUUID());
    tenant.setTenantType(Tenant.TenantType.VENDOR);
    return tenant;
  }
}
