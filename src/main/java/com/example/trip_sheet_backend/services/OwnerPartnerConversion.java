package com.example.trip_sheet_backend.services;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.example.trip_sheet_backend.dtos.OwnerCumDriverRequest.Conversion;
import com.example.trip_sheet_backend.dtos.VendorPartnerRateCardDtos.VendorPartnerRateCardBulkCreateRequestDTO;
import com.example.trip_sheet_backend.dtos.VendorPartnerRateCardDtos.VendorPartnerRateCardCreateRequestDTO;
import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.models.ratecardpackage.RateCardPackage;
import com.example.trip_sheet_backend.repositories.*;
import com.example.trip_sheet_backend.services.VendorPartnerRateCardService.VendorPartnerRateCardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class OwnerPartnerConversion {
  private final TenantRepository tenants;
  private final VendorPartnerRepository partners;
  private final SupplierDriverVehiclesRepository resources;
  private final VendorPartnerRateCardRepository partnerRates;
  private final VendorPartnerRateCardService pricing;

  // Runs inside the locked owner transaction. The existing tenant onboarding flow owns credentials.
  VendorPartner transfer(OwnerCumDriver owner, RateCardPackage pkg, Conversion body, UUID actor) {
    Tenant primary = owner.getTenant();
    if (primary.getId().equals(body.partnerVendorId()) || body.validFrom() > body.validTo()
        || body.validTo() < System.currentTimeMillis())
      throw new ResponseStatusException(BAD_REQUEST, "Select another vendor and a valid contract period");
    Tenant supplier = tenants.findByIdForUpdate(body.partnerVendorId())
        .filter(t -> t.getTenantType() == Tenant.TenantType.VENDOR && Boolean.TRUE.equals(t.getIsActive())
            && !Boolean.TRUE.equals(t.getIsDeleted()))
        .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Active supplier vendor not found"));

    var link = partners.findByPrimaryVendorAndPartnerVendor(primary, supplier).orElseGet(() -> {
      var created = new VendorPartner();
      created.setPrimaryVendor(primary);
      created.setPartnerVendor(supplier);
      created.setCreatedBy(actor.toString());
      created.setOnboardedAt(Instant.now().getEpochSecond());
      return created;
    });
    if (link.getId() != null && (Boolean.TRUE.equals(link.getIsDeleted()) || !Boolean.TRUE.equals(link.getIsActive())
        || link.getContractStatus() != null || !partnerRates.findByVendorPartnerIdAndIsDeletedFalse(link.getId()).isEmpty()))
      throw new ResponseStatusException(CONFLICT, "Partner is inactive or already has a contract or pricing");
    link.setIsAssociateSupplier(true);
    link.setUpdatedBy(actor.toString());
    partners.saveAndFlush(link);

    Driver driver = owner.getDriver();
    var person = new SupplierDriverVehicles();
    person.setType(SupplierDriverVehicles.Type.DRIVER);
    person.setDriver(driver);
    person.setDriverName(driver.getFullName());
    person.setPhone(driver.getAccount().getPhone());
    person.setEmail(driver.getAccount().getEmail());
    var car = new SupplierDriverVehicles();
    car.setType(SupplierDriverVehicles.Type.VEHICLE);
    car.setVehicleType(owner.getVehicle().getVehicleType());
    car.setVehicleNumber(owner.getRegistrationNumber());
    for (var entry : List.of(person, car)) {
      entry.setPrimaryVendor(primary);
      entry.setPartnerVendor(supplier);
      entry.setCreatedBy(actor.toString());
      entry.setUpdatedBy(actor.toString());
      resources.save(entry);
    }

    var request = new VendorPartnerRateCardBulkCreateRequestDTO();
    request.setVendorPartnerId(link.getId());
    request.setPackageName(pkg.getName());
    request.setIsDefaultPackage(true);
    request.setValidFrom(body.validFrom());
    request.setValidTo(body.validTo());
    request.setContractStartDate(body.validFrom());
    request.setContractEndDate(body.validTo());
    request.setPaymentTimelineInDays(body.paymentTimelineInDays());
    request.setRateCards(pkg.getItems().stream().map(item -> {
      var rate = new VendorPartnerRateCardCreateRequestDTO();
      rate.setCity(body.city().trim());
      rate.setVehicleTypeId(car.getVehicleType().getId());
      rate.setDutyTypeId(item.getOwnerDutyType().getId());
      rate.setBaseFare(item.getBaseFare());
      rate.setExtraKmCharges(item.getExtraKmCharges());
      rate.setExtraHrCharges(item.getExtraHrCharges());
      return rate;
    }).toList());
    pricing.createRateCards(request, primary, actor);
    return link;
  }
}
