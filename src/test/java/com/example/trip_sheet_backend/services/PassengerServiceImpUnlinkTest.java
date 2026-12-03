package com.example.trip_sheet_backend.services;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import com.example.trip_sheet_backend.models.PassengerOrganisationTenantMapping;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.UserAccount;
import com.example.trip_sheet_backend.repositories.PassengerOrganisationTenantMappingRepository;
import com.example.trip_sheet_backend.repositories.PeopleTenantRepository;
import com.example.trip_sheet_backend.repositories.TenantRepository;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.repositories.UserAccountRepository;
import com.example.trip_sheet_backend.services.PassengerService.PassengerServiceImp;
import com.example.trip_sheet_backend.services.TripService.TripServiceImp;
import org.junit.jupiter.api.Test;

class PassengerServiceImpUnlinkTest {

    @Test
    void unlinksMappingAndClearsTenantWithoutDisablingGuestAccount() {
        PassengerOrganisationTenantMappingRepository mappings =
                mock(PassengerOrganisationTenantMappingRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        PassengerServiceImp service = newService(mappings, users);

        UUID guestId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        Tenant organisation = organisation();
        UserAccount guest = new UserAccount();
        guest.setId(guestId);
        guest.setTenant(organisation);
        guest.setIsActive(true);
        PassengerOrganisationTenantMapping mapping = mapping(guest, organisation);

        when(mappings.findByUserAccount_IdAndOrganisation_Id(guestId, organisation.getId()))
                .thenReturn(Optional.of(mapping));
        when(mappings.findFirstByUserAccount_IdAndIsActiveTrueAndIsDeletedFalseOrderByLinkedAtDesc(guestId))
                .thenReturn(Optional.empty());

        service.unlinkPassenger(organisation, guestId, adminId);

        assertFalse(mapping.getIsActive());
        assertNull(guest.getTenant());
        assertTrue(guest.getIsActive());
        verify(mappings).save(mapping);
        verify(users).save(guest);
    }

    @Test
    void switchesGuestToAnotherActiveOrganisationWhenUnlinkingCurrentOne() {
        PassengerOrganisationTenantMappingRepository mappings =
                mock(PassengerOrganisationTenantMappingRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        PassengerServiceImp service = newService(mappings, users);

        UUID guestId = UUID.randomUUID();
        Tenant organisation = organisation();
        Tenant otherOrganisation = organisation();
        UserAccount guest = new UserAccount();
        guest.setId(guestId);
        guest.setTenant(organisation);
        PassengerOrganisationTenantMapping mapping = mapping(guest, organisation);
        PassengerOrganisationTenantMapping otherMapping = mapping(guest, otherOrganisation);

        when(mappings.findByUserAccount_IdAndOrganisation_Id(guestId, organisation.getId()))
                .thenReturn(Optional.of(mapping));
        when(mappings.findFirstByUserAccount_IdAndIsActiveTrueAndIsDeletedFalseOrderByLinkedAtDesc(guestId))
                .thenReturn(Optional.of(otherMapping));

        service.unlinkPassenger(organisation, guestId, UUID.randomUUID());

        assertSame(otherOrganisation, guest.getTenant());
        verify(users).save(guest);
    }

    private PassengerServiceImp newService(PassengerOrganisationTenantMappingRepository mappings,
            UserAccountRepository users) {
        return new PassengerServiceImp(
                mock(TenantRepository.class),
                users,
                mock(PeopleTenantRepository.class),
                mock(TripRepository.class),
                mappings,
                mock(TripServiceImp.class));
    }

    private Tenant organisation() {
        Tenant tenant = new Tenant();
        tenant.setId(UUID.randomUUID());
        tenant.setTenantType(Tenant.TenantType.ORGANISATION);
        return tenant;
    }

    private PassengerOrganisationTenantMapping mapping(UserAccount guest, Tenant organisation) {
        PassengerOrganisationTenantMapping mapping = new PassengerOrganisationTenantMapping();
        mapping.setUserAccount(guest);
        mapping.setOrganisation(organisation);
        mapping.setIsActive(true);
        return mapping;
    }
}
