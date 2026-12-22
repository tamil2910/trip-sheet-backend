package com.example.trip_sheet_backend.controllers;

import com.example.trip_sheet_backend.dtos.AuthDtos.LoginRequestDto;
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
    void ambiguousEmailFailsClosed() {
        when(users.findTop2ByEmailIgnoreCase("test@example.com"))
            .thenReturn(List.of(new UserAccount(), new UserAccount()));
        assertTrue(users.findLoginEmail("test@example.com").isEmpty());
    }
}
