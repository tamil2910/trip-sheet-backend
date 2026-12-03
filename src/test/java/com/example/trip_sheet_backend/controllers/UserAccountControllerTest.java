package com.example.trip_sheet_backend.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.trip_sheet_backend.models.PassengerOrganisationTenantMapping;
import com.example.trip_sheet_backend.models.Role;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.UserAccount;
import com.example.trip_sheet_backend.repositories.DriverRepository;
import com.example.trip_sheet_backend.repositories.DriverTenantMappingRepository;
import com.example.trip_sheet_backend.repositories.PassengerOrganisationTenantMappingRepository;
import com.example.trip_sheet_backend.repositories.RoleGroupRepository;
import com.example.trip_sheet_backend.repositories.RoleRepository;
import com.example.trip_sheet_backend.repositories.UserAccountRepository;
import com.example.trip_sheet_backend.security.JwtTokenUtil;
import com.example.trip_sheet_backend.services.RailwayBucketStorageService;
import com.example.trip_sheet_backend.services.UserAccountService.UserAccountServiceImp;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

class UserAccountControllerTest {

    @Test
    void guestProfileListsOrganisationsFromActivePassengerMappings() {
        PassengerOrganisationTenantMappingRepository mappings =
                mock(PassengerOrganisationTenantMappingRepository.class);
        UserAccountController controller = new UserAccountController(
                mock(UserAccountServiceImp.class),
                mock(UserAccountRepository.class),
                mock(ModelMapper.class),
                mock(JwtTokenUtil.class),
                mock(RoleGroupRepository.class),
                mock(RoleRepository.class),
                mock(DriverRepository.class),
                mock(DriverTenantMappingRepository.class),
                new ObjectMapper(),
                mappings,
                mock(RailwayBucketStorageService.class));

        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID());
        Role role = new Role();
        role.setName("GUEST");
        user.setRole(role);

        Tenant organisation = new Tenant();
        organisation.setId(UUID.randomUUID());
        organisation.setTenantName("Titan");
        PassengerOrganisationTenantMapping mapping = new PassengerOrganisationTenantMapping();
        mapping.setOrganisation(organisation);
        when(mappings.findAllByUserAccount_IdAndIsActiveTrueAndIsDeletedFalseOrderByCreatedAtDesc(user.getId()))
                .thenReturn(List.of(mapping));

        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getAttribute("user")).thenReturn(user);

        Map<String, Object> responseUser = (Map<String, Object>) controller.getMyProfileData(request)
                .getBody().getData().get("user");
        List<Map<String, Object>> organisations = (List<Map<String, Object>>) responseUser.get("organisations");

        assertEquals(1, organisations.size());
        assertEquals(organisation.getId(), organisations.get(0).get("id"));
        assertEquals("Titan", organisations.get(0).get("name"));
    }
}
