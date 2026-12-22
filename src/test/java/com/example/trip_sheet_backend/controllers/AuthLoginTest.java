package com.example.trip_sheet_backend.controllers;

import com.example.trip_sheet_backend.dtos.AuthDtos.LoginRequestDto;
import com.example.trip_sheet_backend.dtos.VendorEmployeeDtos.VendorEmployeeCreateRequestDto;
import com.example.trip_sheet_backend.models.Role;
import com.example.trip_sheet_backend.models.RoleGroup;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.VendorEmployee;
import com.example.trip_sheet_backend.services.VendorEmployeeServiceImp;
import java.util.Optional;
import java.util.UUID;
import org.mockito.ArgumentCaptor;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import com.example.trip_sheet_backend.models.UserAccount;
import com.example.trip_sheet_backend.repositories.*;
import com.example.trip_sheet_backend.security.JwtTokenUtil;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthLoginTest {
    private final UserAccountRepository users = mock(UserAccountRepository.class, CALLS_REAL_METHODS);
    private final JwtTokenUtil jwt = mock(JwtTokenUtil.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AuthController controller = new AuthController(users, jwt, null, encoder, null,
        mock(TenantRepository.class), null, mock(PermissionRepository.class), null, null,
        null, null, null, null, null);

    @Test
    void uniqueEmailUsesStoredCaseAndPreservesPasswordWhitespace() {
        UserAccount user = new UserAccount();
        user.setEmail("Test@example.com");
        user.setPassword(encoder.encode(" secret "));
        when(users.findTop2ByEmailIgnoreCase("test@example.com")).thenReturn(List.of(user));
        LoginRequestDto request = new LoginRequestDto();
        request.setIdentifier(" test@example.com ");
        request.setPassword("secret");
        assertFalse(controller.login(request).isSuccess());
        verifyNoInteractions(jwt);
        request.setPassword(" secret ");
        assertTrue(controller.login(request).isSuccess());
        verify(jwt).generateToken(user, Set.of(), "user_login", user.getEmail());
    }

    @Test
    void newVendorEmployeeCanLogInWithProvidedPassword() {
        var employees = mock(VendorEmployeeRepository.class);
        var groups = mock(RoleGroupRepository.class);
        var roles = mock(RoleRepository.class);
        var service = new VendorEmployeeServiceImp(employees, users, groups, roles, encoder);
        Tenant tenant = new Tenant();
        tenant.setId(UUID.randomUUID());
        tenant.setTenantType(Tenant.TenantType.VENDOR);
        RoleGroup group = new RoleGroup();
        group.setId(UUID.randomUUID());
        group.setTenant(tenant);
        group.setPermissions(Set.of());
        group.setName("Staff");
        var create = new VendorEmployeeCreateRequestDto();
        create.setIsUser(true);
        create.setEmail("staff@example.com");
        create.setPassword("Example#2046");
        create.setRoleGroupIds(Set.of(group.getId()));
        when(groups.findAllById(create.getRoleGroupIds())).thenReturn(List.of(group));
        when(roles.findByName("USER")).thenReturn(Optional.of(new Role()));
        when(users.save(any(UserAccount.class))).thenAnswer(returnsFirstArg());
        when(employees.save(any(VendorEmployee.class))).thenAnswer(returnsFirstArg());

        service.create(create, tenant, UUID.randomUUID());
        var saved = ArgumentCaptor.forClass(UserAccount.class);
        verify(users).save(saved.capture());
        assertNotEquals(create.getPassword(), saved.getValue().getPassword());
        when(users.findByEmail(create.getEmail())).thenReturn(Optional.of(saved.getValue()));
        var login = new LoginRequestDto();
        login.setIdentifier(create.getEmail());
        login.setPassword(create.getPassword());
        assertTrue(controller.login(login).isSuccess());
    }

    @Test
    void ambiguousEmailFailsClosed() {
        when(users.findTop2ByEmailIgnoreCase("test@example.com"))
            .thenReturn(List.of(new UserAccount(), new UserAccount()));
        assertTrue(users.findLoginEmail("test@example.com").isEmpty());
    }
}
