package com.example.trip_sheet_backend.repositories;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import com.example.trip_sheet_backend.models.ratecardpackage.RateCardPackage;

public interface RateCardPackageRepository extends JpaRepository<RateCardPackage, UUID> {
  @org.springframework.data.jpa.repository.Query("""
      select p from RateCardPackage p join fetch p.ownerCumDriver o
      where o.tenant.id = :tenantId and o.driver.id = :driverId and o.vehicle.id = :vehicleId
        and o.isDeleted = false and p.isDefault = true and p.isDeleted = false
      """)
  Optional<RateCardPackage> findOwnerPackage(UUID tenantId, UUID driverId, UUID vehicleId);

  @EntityGraph(attributePaths = "items")
  List<RateCardPackage> findByVendorPartner_IdAndIsDeletedFalseOrderByCreatedAtDesc(UUID vendorPartnerId);
  @EntityGraph(attributePaths = "items")
  List<RateCardPackage> findByVendorOrganisation_IdAndIsDeletedFalseOrderByCreatedAtDesc(UUID vendorOrganisationId);
  Optional<RateCardPackage> findByVendorPartner_IdAndIsDefaultTrueAndIsDeletedFalse(UUID vendorPartnerId);
  Optional<RateCardPackage> findByVendorOrganisation_IdAndIsDefaultTrueAndIsDeletedFalse(UUID vendorOrganisationId);
  Optional<RateCardPackage> findByVendorOrganisation_IdAndNameIgnoreCaseAndIsDeletedFalse(UUID vendorOrganisationId, String name);
  Optional<RateCardPackage> findByIdAndIsDeletedFalse(UUID id);
}
