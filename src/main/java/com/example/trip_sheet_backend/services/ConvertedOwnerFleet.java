package com.example.trip_sheet_backend.services;

import java.util.UUID;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleInfoDto;
import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.repositories.DriverTenantMappingRepository;
import com.example.trip_sheet_backend.repositories.OwnerCumDriverRepository;
import com.example.trip_sheet_backend.services.VehicleService.VehicleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.CONFLICT;

@Service
@RequiredArgsConstructor
public class ConvertedOwnerFleet {
  private final OwnerCumDriverRepository owners;
  private final DriverTenantMappingRepository drivers;
  private final VehicleService vehicles;

  // Called in the pricing review transaction. Keep the original vehicle for historical trips.
  public void activateIfApproved(VendorPartner link, UUID actor) {
    if (link.getContractStatus() != VendorPartner.ContractStatus.ACTIVE) return;
    var owner = owners.findByConvertedPartner_IdAndSupplierLinkedAtIsNull(link.getId()).orElse(null);
    if (owner == null) return;
    var supplier = link.getPartnerVendor();
    var vehicle = owner.getVehicle();
    var info = new VehicleInfoDto();
    info.setVehicleNumber(owner.getRegistrationNumber());
    info.setVehicleTypeId(vehicle.getVehicleType().getId().toString());
    info.setModelName(vehicle.getModelName());
    info.setFuelType(VehicleInfoDto.TypeFuel.valueOf(vehicle.getFuelType().name()));
    info.setColour(vehicle.getColour());
    info.setRegisteredOwnerName(owner.getDriver().getFullName());
    var target = vehicles.createOrLinkVehicle(info, supplier, actor).getVehicle();
    if (!target.getVehicleType().getId().equals(vehicle.getVehicleType().getId()))
      throw new ResponseStatusException(CONFLICT, "Supplier vehicle type does not match the owner vehicle");

    var driver = owner.getDriver();
    var membership = drivers.findByDriver_IdAndTenant_Id(driver.getId(), supplier.getId()).orElseGet(() -> {
      var created = new DriverTenantMapping();
      created.setTenant(supplier);
      created.setDriver(driver);
      created.setCreatedBy(actor.toString());
      created.setLinkedAt(System.currentTimeMillis());
      return created;
    });
    if (Boolean.TRUE.equals(membership.getIsDeleted()) || !Boolean.TRUE.equals(membership.getActive()))
      throw new ResponseStatusException(CONFLICT, "Supplier driver membership is inactive");
    drivers.save(membership);
    owner.setSupplierLinkedAt(System.currentTimeMillis());
    owner.setUpdatedBy(actor.toString());
  }
}
