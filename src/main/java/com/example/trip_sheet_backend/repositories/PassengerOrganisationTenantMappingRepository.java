package com.example.trip_sheet_backend.repositories;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.PassengerOrganisationTenantMapping;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PassengerOrganisationTenantMappingRepository extends BaseRepository<PassengerOrganisationTenantMapping, UUID> {
    Optional<PassengerOrganisationTenantMapping> findByUserAccount_IdAndOrganisation_Id(UUID userId, UUID organisationId);
    boolean existsByUserAccount_IdAndOrganisation_Id(UUID userId, UUID organisationId);

    @EntityGraph(attributePaths = "organisation")
    List<PassengerOrganisationTenantMapping> findAllByUserAccount_IdAndIsActiveTrueAndIsDeletedFalseOrderByCreatedAtDesc(
            UUID userId);

    @EntityGraph(attributePaths = "userAccount")
    List<PassengerOrganisationTenantMapping> findAllByOrganisation_IdAndIsActiveTrueAndIsDeletedFalseOrderByLinkedAtDesc(
            UUID organisationId);

    @EntityGraph(attributePaths = "organisation")
    Optional<PassengerOrganisationTenantMapping> findFirstByUserAccount_IdAndIsActiveTrueAndIsDeletedFalseOrderByLinkedAtDesc(
            UUID userId);
}