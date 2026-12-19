package com.example.trip_sheet_backend.controllers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import com.example.trip_sheet_backend.services.DriverAttendanceService;

class DriverAttendanceAccessTest {
    @Configuration
    @EnableMethodSecurity
    static class Security {}

    @Test
    void manualCreationDoesNotGrantEditing() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(Security.class, DriverAttendanceController.class);
            context.registerBean(DriverAttendanceService.class, () -> mock(DriverAttendanceService.class));
            context.refresh();
            var controller = context.getBean(DriverAttendanceController.class);
            var request = new MockHttpServletRequest();
            var id = UUID.randomUUID();
            for (String authority : new String[]{"ROLE_FLEET_MANAGER", "CAN_CREATE_DRIVER_ATTENDANCE",
                    "CAN_UPDATE_ATTENDANCE", "CAN_READ_ATTENDANCE"}) {
                SecurityContextHolder.getContext().setAuthentication(
                        new TestingAuthenticationToken("user", null, authority));
                if (authority.equals("CAN_READ_ATTENDANCE")) {
                    assertThrows(AccessDeniedException.class, () -> controller.create(id, null, request));
                } else {
                    assertEquals(201, controller.create(id, null, request).getStatusCode().value());
                }
                if (!authority.equals("CAN_UPDATE_ATTENDANCE")) {
                    assertThrows(AccessDeniedException.class, () -> controller.update(id, null, request));
                }
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
