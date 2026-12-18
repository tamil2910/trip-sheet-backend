package com.example.trip_sheet_backend.repositories;

import java.util.UUID;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.trip_sheet_backend.models.OwnerCumDriver;

public interface OwnerCumDriverRepository extends JpaRepository<OwnerCumDriver, UUID> {
  @Query("select count(o) > 0 from OwnerCumDriver o where o.isDeleted = false and (o.driver.id = :driverId or o.vehicle.id = :vehicleId)")
  boolean existsByDriver_IdOrVehicle_Id(UUID driverId, UUID vehicleId);

  @Query("""
      select o from OwnerCumDriver o where o.tenant.id = :tenantId and o.isDeleted = false
      and (:active is null or o.active = :active)
      and (:search is null or lower(o.driver.fullName) like lower(concat('%', :search, '%'))
        or lower(o.registrationNumber) like lower(concat('%', :search, '%'))
        or o.driver.account.phone like concat('%', :search, '%'))
      """)
  Page<OwnerCumDriver> search(UUID tenantId, Boolean active, String search, Pageable pageable);

  Optional<OwnerCumDriver> findByIdAndTenant_IdAndIsDeletedFalse(UUID id, UUID tenantId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from OwnerCumDriver o where o.id = :id and o.tenant.id = :tenantId and o.isDeleted = false")
  Optional<OwnerCumDriver> lockOwner(UUID id, UUID tenantId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<OwnerCumDriver> findByConvertedPartner_IdAndSupplierLinkedAtIsNull(UUID partnerId);

  boolean existsByLicenceNumberOrRegistrationNumber(String licenceNumber, String registrationNumber);
}
