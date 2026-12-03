package com.example.trip_sheet_backend.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import com.example.trip_sheet_backend.models.PassengerOrganisationTenantMapping;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.UserAccount;
import com.example.trip_sheet_backend.services.PassengerService.PassengerService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

class PassengerControllerTest {

    @Test
    void listsOnlyPassengersReturnedForAuthenticatedOrganisation() {
        PassengerService passengerService = mock(PassengerService.class);
        PassengerController controller = new PassengerController(passengerService);

        Tenant organisation = new Tenant();
        organisation.setId(UUID.randomUUID());
        organisation.setTenantType(Tenant.TenantType.ORGANISATION);

        UserAccount guest = new UserAccount();
        guest.setId(UUID.randomUUID());
        guest.setUsername("guest_user");
        guest.setEmail("guest@example.com");
        guest.setPhone("1234567890");
        guest.setIsActive(true);

        PassengerOrganisationTenantMapping mapping = new PassengerOrganisationTenantMapping();
        mapping.setUserAccount(guest);
        mapping.setLinkedAt(123L);
        when(passengerService.getLinkedPassengers(organisation)).thenReturn(List.of(mapping));

        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getAttribute("tenant")).thenReturn(organisation);

        var response = controller.getLinkedPassengers(request).getBody();

        assertEquals(true, response.isSuccess());
        assertEquals(1, response.getData().size());
        assertEquals(guest.getId(), response.getData().get(0).userId());
        assertEquals(guest.getEmail(), response.getData().get(0).email());
        assertEquals(123L, response.getData().get(0).linkedAt());
    }

    @Test
    void unlinksPassengerForAuthenticatedOrganisation() {
        PassengerService passengerService = mock(PassengerService.class);
        PassengerController controller = new PassengerController(passengerService);

        Tenant organisation = new Tenant();
        organisation.setId(UUID.randomUUID());
        organisation.setTenantType(Tenant.TenantType.ORGANISATION);
        UserAccount admin = new UserAccount();
        admin.setId(UUID.randomUUID());
        UUID passengerUserId = UUID.randomUUID();

        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getAttribute("tenant")).thenReturn(organisation);
        when(request.getAttribute("user")).thenReturn(admin);

        var response = controller.unlinkPassenger(request, passengerUserId).getBody();

        assertEquals(true, response.isSuccess());
        verify(passengerService).unlinkPassenger(organisation, passengerUserId, admin.getId());
    }
}
