package com.example.trip_sheet_backend.services;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import com.example.trip_sheet_backend.dtos.DriverDtos.DriverCreateOrLinkRequestDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleInfoDto;
import com.example.trip_sheet_backend.dtos.OwnerCumDriverRequest;
import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.models.ratecardpackage.*;
import com.example.trip_sheet_backend.repositories.*;
import com.example.trip_sheet_backend.services.DriverService.DriverService;
import com.example.trip_sheet_backend.services.VehicleDriverService.VehicleDriverServiceImp;
import com.example.trip_sheet_backend.services.VehicleService.VehicleService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class OwnerCumDriverService {
  private final DriverService drivers;
  private final VehicleService vehicles;
  private final VehicleDriverServiceImp mappings;
  private final DriverTenantMappingRepository driverTenants;
  private final OwnerCumDriverRepository owners;
  private final DutyTypeRepository duties;
  private final RateCardPackageRepository packages;

  public record Created(UUID ownerCumDriverId, UUID driverId, UUID vehicleId,
      UUID vehicleDriverMappingId, boolean isOwnerCumDriver, String fullName,
      String vehicleNumber, PackageSummary rateCardPackage) {}
  public record PackageSummary(UUID id, String name, int totalItems) {}

  @Transactional(rollbackFor = Exception.class)
  public Created create(OwnerCumDriverRequest body, HttpServletRequest request) {
    Tenant tenant = (Tenant) request.getAttribute("tenant");
    UUID actor = (UUID) request.getAttribute("createdBy");
    if (tenant == null || tenant.getTenantType() != Tenant.TenantType.VENDOR || actor == null ||
        (body.tenantId() != null && !tenant.getId().equals(body.tenantId()))) {
      throw new ResponseStatusException(FORBIDDEN, "A matching vendor account is required");
    }

    var person = body.driverInfo();
    var car = body.vehicleInfo();
    String licence = normalize(person.licenceNumber());
    String registration = normalize(car.registrationNumber());
    if (owners.existsByLicenceNumberOrRegistrationNumber(licence, registration)) {
      throw new ResponseStatusException(CONFLICT,
          "Driver or vehicle already registered. Additional vehicles require a Vendor Partner.");
    }
    RateCardPackage pkg = buildPackage(body, actor);

    var driverRequest = new DriverCreateOrLinkRequestDto();
    driverRequest.setFullName(person.fullName().trim());
    driverRequest.setPhone(person.phoneNumber());
    driverRequest.setEmail(person.email());
    driverRequest.setLicenseNumber(licence);
    driverRequest.setLicenseExpiry(person.licenceExpiry().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());
    driverRequest.setBloodGroup(person.bloodGroup());
    var driverResult = drivers.createOrLinkDriver(driverRequest, tenant, actor);
    if (!"DRIVER_CREATED".equals(driverResult.getAction())) {
      throw new ResponseStatusException(CONFLICT, "Driver already exists");
    }
    Driver driver = driverResult.getDriver();

    var vehicleRequest = new VehicleInfoDto();
    vehicleRequest.setVehicleNumber(registration);
    vehicleRequest.setModelName(car.model().trim());
    vehicleRequest.setVehicleTypeId(car.vehicleTypeId().toString());
    vehicleRequest.setFuelType(car.fuelType());
    vehicleRequest.setColour(car.colour());
    vehicleRequest.setRegisteredOwnerName(driver.getFullName());
    var vehicleResult = vehicles.createOrLinkVehicle(vehicleRequest, tenant, actor);
    if (!"VEHICLE_CREATED".equals(vehicleResult.getAction())) {
      throw new ResponseStatusException(CONFLICT, "Vehicle already exists");
    }
    Vehicle vehicle = vehicleResult.getVehicle();
    var mapping = mappings.createOrActivateVehicleDriverMapping(tenant, vehicle.getId(), driver.getId(), actor);
    var membership = driverTenants.findByTenant_IdAndDriver_Id(tenant.getId(), driver.getId()).orElseThrow();
    membership.setIsOwnerCumDriver(true);

    OwnerCumDriver owner = new OwnerCumDriver();
    owner.setTenant(tenant);
    owner.setDriver(driver);
    owner.setVehicle(vehicle);
    owner.setLicenceNumber(licence);
    owner.setRegistrationNumber(registration);
    owner.setCreatedBy(actor.toString());
    owner.setUpdatedBy(actor.toString());
    owners.save(owner);

    pkg.setOwnerCumDriver(owner);
    pkg.setName(driver.getFullName() + " - " + vehicle.getVehicleNumber());
    packages.saveAndFlush(pkg);
    return new Created(owner.getId(), driver.getId(), vehicle.getId(), mapping.getId(), true,
        driver.getFullName(), vehicle.getVehicleNumber(),
        new PackageSummary(pkg.getId(), pkg.getName(), pkg.getItems().size()));
  }

  static String normalize(String value) {
    String normalized = value.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    if (normalized.isEmpty()) {
      throw new ResponseStatusException(BAD_REQUEST, "Invalid licence or registration number");
    }
    return normalized;
  }

  private RateCardPackage buildPackage(OwnerCumDriverRequest body, UUID actor) {
    RateCardPackage pkg = new RateCardPackage();
    pkg.setIsDefault(true);
    pkg.setValidFrom(Instant.now().toEpochMilli());
    pkg.setCreatedBy(actor.toString());
    pkg.setUpdatedBy(actor.toString());
    replaceRates(pkg, body.rateCardItems(), actor);
    return pkg;
  }

  public void replaceRates(RateCardPackage pkg, List<OwnerCumDriverRequest.Rate> rates, UUID actor) {
    Map<UUID, RateCardPackageItem> existing = new HashMap<>();
    for (var item : pkg.getItems()) existing.put(item.getOwnerDutyType().getId(), item);
    Set<UUID> seen = new HashSet<>();
    for (var rate : rates) {
      if (!seen.add(rate.dutyTypeId())) {
        throw new ResponseStatusException(BAD_REQUEST, "Duplicate duty type");
      }
      DutyType duty = duties.findById(rate.dutyTypeId())
          .filter(d -> !Boolean.TRUE.equals(d.getIsDeleted()))
          .orElseThrow(() -> new ResponseStatusException(BAD_REQUEST, "Unknown duty type"));
      RateCardPackageItem item = existing.remove(rate.dutyTypeId());
      if (item == null) {
        item = new RateCardPackageItem();
        item.setCreatedBy(actor.toString());
        pkg.getItems().add(item);
      }
      item.setRateCardPackage(pkg);
      item.setOwnerDutyType(duty);
      item.setBaseFare(rate.baseFare());
      item.setExtraKmCharges(rate.extraKmCharges());
      item.setExtraHrCharges(rate.extraHrCharges());
      item.setUpdatedBy(actor.toString());
    }
    pkg.getItems().removeAll(existing.values());
    pkg.setUpdatedBy(actor.toString());
  }
}
