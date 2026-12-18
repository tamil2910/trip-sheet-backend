package com.example.trip_sheet_backend.services;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import com.example.trip_sheet_backend.dtos.OwnerCumDriverRequest.*;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleInfoDto.TypeFuel;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleUpdateRequestDto;
import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.models.Trip.TripStatus;
import com.example.trip_sheet_backend.models.ratecardpackage.RateCardPackage;
import com.example.trip_sheet_backend.repositories.*;
import com.example.trip_sheet_backend.services.VehicleService.VehicleService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OwnerCumDriverManagement {
  private final OwnerCumDriverRepository owners;
  private final RateCardPackageRepository packages;
  private final DriverTenantMappingRepository driverLinks;
  private final VehicleTenantMappingRepository vehicleLinks;
  private final VehicleDriverMappingRepository assignments;
  private final TripRepository trips;
  private final UserAccountRepository accounts;
  private final VehicleService vehicles;
  private final OwnerCumDriverService creation;
  private final OwnerPartnerConversion conversion;

  public record Summary(UUID ownerCumDriverId, UUID driverId, UUID vehicleId, String fullName,
      String phoneNumber, String vehicleNumber, boolean active, boolean isOwnerCumDriver) {}
  public record Details(UUID ownerCumDriverId, UUID driverId, UUID vehicleId, boolean active,
      boolean isOwnerCumDriver, DriverInfo driverInfo, VehicleInfo vehicleInfo, PackageView rateCardPackage) {}
  public record PackageView(UUID id, String name, Long validFrom, List<Rate> rateCardItems) {}
  public record Converted(UUID ownerCumDriverId, UUID vendorPartnerId, UUID partnerVendorId,
      VendorPartner.ContractStatus contractStatus, boolean isOwnerCumDriver) {}

  private UUID vendorId(HttpServletRequest request) {
    Tenant tenant = (Tenant) request.getAttribute("tenant");
    if (tenant == null || tenant.getId() == null || tenant.getTenantType() != Tenant.TenantType.VENDOR)
      throw new ResponseStatusException(FORBIDDEN, "Vendor account required");
    return tenant.getId();
  }

  private UUID actor(HttpServletRequest request) {
    if (request.getAttribute("userId") instanceof UUID id) return id;
    throw new ResponseStatusException(FORBIDDEN, "Authenticated user required");
  }

  private OwnerCumDriver find(UUID id, HttpServletRequest request, boolean lock) {
    UUID tenant = vendorId(request);
    return (lock ? owners.lockOwner(id, tenant) : owners.findByIdAndTenant_IdAndIsDeletedFalse(id, tenant))
        .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Owner-cum-driver not found"));
  }

  private RateCardPackage current(OwnerCumDriver o) {
    return packages.findOwnerPackage(o.getTenant().getId(), o.getDriver().getId(), o.getVehicle().getId())
        .orElseThrow(() -> new ResponseStatusException(CONFLICT, "Owner rate package missing"));
  }

  public Page<Summary> list(Boolean active, String search, Pageable pageable, HttpServletRequest request) {
    return owners.search(vendorId(request), active, search == null ? null : search.trim(), pageable)
        .map(this::summary);
  }

  private Summary summary(OwnerCumDriver o) {
    Driver d = o.getDriver();
    return new Summary(o.getId(), d.getId(), o.getVehicle().getId(), d.getFullName(),
        d.getAccount().getPhone(), o.getRegistrationNumber(), o.isActive(), true);
  }

  public Details details(UUID id, HttpServletRequest request) {
    OwnerCumDriver owner = find(id, request, false);
    return details(owner, current(owner));
  }

  private Details details(OwnerCumDriver owner, RateCardPackage pkg) {
    Driver d = owner.getDriver();
    Vehicle v = owner.getVehicle();
    var person = new DriverInfo(d.getFullName(), d.getAccount().getPhone(), d.getAccount().getEmail(),
        d.getLicenseNumber(), Instant.ofEpochMilli(d.getLicenseExpiry()).atOffset(ZoneOffset.UTC).toLocalDate(),
        d.getBloodGroup());
    var car = new VehicleInfo(v.getVehicleNumber(), v.getModelName(), v.getVehicleType().getId(),
        TypeFuel.valueOf(v.getFuelType().name()), v.getColour());
    return new Details(owner.getId(), d.getId(), v.getId(), owner.isActive(), true, person, car, view(pkg));
  }

  private PackageView view(RateCardPackage pkg) {
    return new PackageView(pkg.getId(), pkg.getName(), pkg.getValidFrom(), pkg.getItems().stream()
        .map(i -> new Rate(i.getOwnerDutyType().getId(), i.getBaseFare(), i.getExtraKmCharges(), i.getExtraHrCharges()))
        .toList());
  }

  public PackageView rates(UUID id, HttpServletRequest request) {
    return view(current(find(id, request, false)));
  }

  @Transactional
  public PackageView updateRates(UUID id, List<Rate> rates, HttpServletRequest request) {
    var pkg = current(find(id, request, true));
    creation.replaceRates(pkg, rates, actor(request));
    return view(pkg);
  }

  @Transactional
  public Details update(UUID id, Update body, HttpServletRequest request) {
    var owner = find(id, request, true);
    UUID actor = actor(request);
    var pkg = current(owner);
    var person = body.driverInfo();
    var car = body.vehicleInfo();
    var d = owner.getDriver();
    var account = d.getAccount();
    var v = owner.getVehicle();
    String licence = OwnerCumDriverService.normalize(person.licenceNumber());
    String number = OwnerCumDriverService.normalize(car.registrationNumber());
    if (!licence.equals(owner.getLicenceNumber()) || !number.equals(owner.getRegistrationNumber())
        || !car.vehicleTypeId().equals(v.getVehicleType().getId())) requireIdle(owner);
    String email = person.email() == null || person.email().isBlank() ? null : person.email().trim().toLowerCase(Locale.ROOT);
    if (accounts.findByPhone(person.phoneNumber()).filter(a -> !a.getId().equals(account.getId())).isPresent()
        || (email != null && accounts.findByEmail(email).filter(a -> !a.getId().equals(account.getId())).isPresent()))
      throw new ResponseStatusException(CONFLICT, "Phone or email already in use");
    if (driverLinks.findByDriver_Id(d.getId()).stream().anyMatch(link ->
        !link.getTenant().getId().equals(owner.getTenant().getId()) && Boolean.TRUE.equals(link.getActive())))
      throw new ResponseStatusException(CONFLICT, "Cannot edit a shared driver profile");
    account.setEmail(email);
    account.setPhone(person.phoneNumber());
    account.setLoginType(email == null ? UserAccount.LoginType.PHONE : UserAccount.LoginType.EMAIL);
    account.setUpdatedBy(actor.toString());
    d.setFullName(person.fullName().trim());
    d.setLicenseNumber(licence);
    d.setLicenseExpiry(person.licenceExpiry().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());
    d.setBloodGroup(person.bloodGroup());
    d.setUpdatedBy(actor.toString());
    owner.setLicenceNumber(licence);
    owner.setRegistrationNumber(number);
    owner.setUpdatedBy(actor.toString());
    var changes = new VehicleUpdateRequestDto();
    changes.setVehicleNumber(number);
    changes.setModelName(car.model().trim());
    changes.setVehicleTypeId(car.vehicleTypeId().toString());
    changes.setFuelType(Vehicle.typeFuel.valueOf(car.fuelType().name()));
    changes.setRegisteredOwnerName(d.getFullName());
    v.setColour(car.colour());
    vehicles.updateVehicleByTenant(owner.getTenant(), v.getId(), changes, actor);
    pkg.setName(d.getFullName() + " - " + number);
    pkg.setUpdatedBy(actor.toString());
    if (body.rateCardItems() != null) creation.replaceRates(pkg, body.rateCardItems(), actor);
    return details(owner, pkg);
  }

  private void requireIdle(OwnerCumDriver o) {
    if (trips.hasOpenOwnerTrips(o.getTenant().getId(), o.getDriver().getId(), o.getVehicle().getId(),
        List.of(TripStatus.COMPLETED, TripStatus.CLOSED, TripStatus.CANCELLED, TripStatus.FAILED,
            TripStatus.NO_SHOW, TripStatus.EXPIRED, TripStatus.VENDOR_CANCELLED)))
      throw new ResponseStatusException(CONFLICT, "Driver or vehicle has an open trip");
  }

  private void setActive(OwnerCumDriver o, boolean active, boolean archive, UUID actor) {
    UUID tenant = o.getTenant().getId(), driver = o.getDriver().getId(), vehicle = o.getVehicle().getId();
    var driverLink = driverLinks.findByTenant_IdAndDriver_Id(tenant, driver).orElseThrow();
    var vehicleLink = vehicleLinks.findByTenant_IdAndVehicle_Id(tenant, vehicle).orElseThrow();
    var assignment = assignments.findByDriverIdAndVehicleIdAndTenantId(driver, vehicle, tenant).orElseThrow();
    driverLink.setActive(active);
    driverLink.setIsOwnerCumDriver(!archive);
    vehicleLink.setActive(active);
    assignment.setIsActive(active);
    o.setActive(active);
    for (var record : List.of(o, driverLink, vehicleLink, assignment)) record.setUpdatedBy(actor.toString());
    if (archive) {
      o.setIsDeleted(true);
      o.setDeletedBy(actor.toString());
      o.setDeletedAt(System.currentTimeMillis());
    }
  }

  @Transactional
  public Summary status(UUID id, boolean active, HttpServletRequest request) {
    var owner = find(id, request, true);
    if (!active) requireIdle(owner);
    setActive(owner, active, false, actor(request));
    return summary(owner);
  }

  @Transactional
  public void delete(UUID id, HttpServletRequest request) {
    var owner = find(id, request, true);
    requireIdle(owner);
    setActive(owner, false, true, actor(request));
  }

  @Transactional
  public Converted convert(UUID id, Conversion body, HttpServletRequest request) {
    var owner = find(id, request, true);
    requireIdle(owner);
    UUID actor = actor(request);
    var partner = conversion.transfer(owner, current(owner), body, actor);
    owner.setConvertedPartner(partner);
    setActive(owner, false, true, actor);
    return new Converted(id, partner.getId(), partner.getPartnerVendor().getId(), partner.getContractStatus(), false);
  }
}
