package com.example.trip_sheet_backend.services;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import com.example.trip_sheet_backend.controllers.VendorEmployeeAttendanceController.DutyLoginRequest;
import com.example.trip_sheet_backend.controllers.VendorEmployeeAttendanceController.DutyLoginStatus;
import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.repositories.VendorEmployeeAttendanceRepository;
import com.example.trip_sheet_backend.repositories.VendorEmployeeRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

class DutyLoginLocationTest {
    private final VendorEmployeeRepository employees = mock(VendorEmployeeRepository.class);
    private final VendorEmployeeAttendanceRepository rows = mock(VendorEmployeeAttendanceRepository.class);
    private final VendorEmployeeAttendanceServiceImp service = new VendorEmployeeAttendanceServiceImp(employees, rows);

    @Test
    void savesCoordinatesAndSupportsLegacyRequests() throws Exception {
        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID());
        Tenant tenant = new Tenant();
        tenant.setTenantType(Tenant.TenantType.VENDOR);
        VendorEmployee employee = new VendorEmployee();
        employee.setTenant(tenant);
        employee.setId(UUID.randomUUID());
        when(employees.findByAccount_IdAndIsUserTrue(user.getId())).thenReturn(Optional.of(employee));
        when(rows.save(any(VendorEmployeeAttendance.class))).thenAnswer(call -> call.getArgument(0));
        for (String json : new String[]{"{\"isDutyLogin\":true,\"lat\":0,\"lng\":-80.24}", "{\"isDutyLogin\":true}"}) {
            DutyLoginRequest body = new ObjectMapper().readValue(json, DutyLoginRequest.class);
            service.clockIn(user, body.isDutyLogin(), body.lat(), body.lng());
            Double lat = json.contains("lat") ? 0.0 : null;
            Double lng = json.contains("lng") ? -80.24 : null;
            var saved = org.mockito.ArgumentCaptor.forClass(VendorEmployeeAttendance.class);
            verify(rows).save(saved.capture());
            when(rows.findByVendorEmployee_IdAndAttendanceDate(eq(employee.getId()), any()))
                    .thenReturn(Optional.of(saved.getValue()), Optional.empty());
            var status = new DutyLoginStatus(true, service.getDutyLoginStatus(user));
            var mapper = new ObjectMapper().findAndRegisterModules();
            var attendance = mapper.valueToTree(status).get("attendance");
            assertEquals(mapper.valueToTree(lat), attendance.get("lat"));
            assertEquals(mapper.valueToTree(lng), attendance.get("lng"));
            clearInvocations(rows);
        }
    }

    @Test
    void rejectsPartialOrInvalidLocation() {
        assertThrows(ResponseStatusException.class, () -> service.clockIn(null, true, 1.0, null));
        assertThrows(ResponseStatusException.class, () -> service.clockIn(null, true, 91.0, 0.0));
        assertThrows(ResponseStatusException.class, () -> service.clockIn(null, true, 0.0, -181.0));
        verifyNoInteractions(rows);
    }
}
