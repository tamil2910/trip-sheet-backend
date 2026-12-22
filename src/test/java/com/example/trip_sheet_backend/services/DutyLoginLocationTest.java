package com.example.trip_sheet_backend.services;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import com.example.trip_sheet_backend.dtos.AttendanceDtos.DutyLoginRequest;
import com.example.trip_sheet_backend.dtos.AttendanceDtos.DutyLocation;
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
        for (String json : new String[]{"{\"isDutyLogin\":true,\"lat\":0,\"lng\":-80.24,\"address\":\"Chennai\"}", "{\"isDutyLogin\":true}"}) {
            DutyLoginRequest body = new ObjectMapper().readValue(json, DutyLoginRequest.class);
            var post = service.clockIn(user, body);
            assertEquals(json.contains("address") ? "Chennai" : null, post.getAddress());
            Double lat = json.contains("lat") ? 0.0 : null;
            Double lng = json.contains("lng") ? -80.24 : null;
            var saved = org.mockito.ArgumentCaptor.forClass(VendorEmployeeAttendance.class);
            verify(rows).save(saved.capture());
            when(rows.findByVendorEmployee_IdAndAttendanceDate(eq(employee.getId()), any()))
                    .thenReturn(Optional.of(saved.getValue()), Optional.of(saved.getValue()), Optional.empty());
            var status = new DutyLoginStatus(true, service.getDutyLoginStatus(user));
            var mapper = new ObjectMapper().findAndRegisterModules();
            var attendance = mapper.valueToTree(status).get("attendance");
            assertEquals(mapper.valueToTree(lat), attendance.get("lat"));
            assertEquals(mapper.valueToTree(lng), attendance.get("lng"));
            assertEquals(mapper.valueToTree(post.getAddress()), attendance.get("address"));
            var location = lat == null ? DutyLocation.EMPTY : new DutyLocation(12.9, 80.1, "Tambaram");
            var logout = service.clockOut(user, location);
            assertEquals(post.getAddress(), logout.getAddress());
            assertEquals(location.lat(), logout.getLogoutLat());
            assertEquals(location.lng(), logout.getLogoutLng());
            assertEquals(location.address(), logout.getLogoutAddress());
            clearInvocations(rows);
        }
    }

    @Test
    void driverLocationRoundTrips() {
        var records = mock(com.example.trip_sheet_backend.repositories.DriverAttendanceRepository.class);
        var drivers = mock(com.example.trip_sheet_backend.repositories.DriverRepository.class);
        var mappings = mock(com.example.trip_sheet_backend.repositories.DriverTenantMappingRepository.class);
        var driverService = new DriverAttendanceService(records, drivers, mappings);
        var user = new UserAccount();
        user.setId(UUID.randomUUID());
        var driver = new Driver();
        driver.setId(UUID.randomUUID());
        var mapping = mock(DriverTenantMapping.class);
        when(mapping.getTenant()).thenReturn(new Tenant());
        when(drivers.findByAccount_Id(user.getId())).thenReturn(Optional.of(driver));
        when(mappings.findFirstByDriver_IdAndActiveTrueAndIsDeletedFalseOrderByLinkedAtDesc(driver.getId()))
                .thenReturn(Optional.of(mapping));
        when(records.save(any(DriverAttendance.class))).thenAnswer(call -> call.getArgument(0));
        var post = driverService.clockIn(user, new DutyLoginRequest(true, 13.0827, 80.2707, "Chennai"));
        assertEquals("Chennai", post.getAddress());
        var saved = org.mockito.ArgumentCaptor.forClass(DriverAttendance.class);
        verify(records).save(saved.capture());
        when(records.findByDriver_IdAndAttendanceDate(eq(driver.getId()), any())).thenReturn(Optional.of(saved.getValue()));
        var get = driverService.status(user);
        assertEquals("Chennai", get.getAddress());
        assertEquals(13.0827, get.getLat());
        assertEquals(80.2707, get.getLng());
        var logout = driverService.clockOut(user, new DutyLocation(12.9, 80.1, "Tambaram"));
        assertEquals("Chennai", logout.getAddress());
        assertEquals(12.9, logout.getLogoutLat());
        assertEquals(80.1, logout.getLogoutLng());
        assertEquals("Tambaram", driverService.status(user).getLogoutAddress());
    }

    @Test
    void vendorListReturnsLocationOnTheMatchingDayOnly() {
        Tenant tenant = new Tenant();
        tenant.setId(UUID.randomUUID());
        tenant.setTenantType(Tenant.TenantType.VENDOR);
        VendorEmployee employee = new VendorEmployee();
        employee.setId(UUID.randomUUID());
        var first = new VendorEmployeeAttendance();
        first.setVendorEmployee(employee);
        first.setAttendanceDate(java.time.LocalDate.of(2026, 12, 1));
        first.setDutyLoginAddress("Chennai");
        first.setDutyLoginLat(13.0827);
        first.setDutyLoginLng(80.2707);
        first.setDutyLogoutAddress("Tambaram");
        first.setDutyLogoutLat(12.9);
        first.setDutyLogoutLng(80.1);
        var second = new VendorEmployeeAttendance();
        second.setVendorEmployee(employee);
        second.setAttendanceDate(first.getAttendanceDate().plusDays(1));
        when(employees.findAllByTenant_IdAndIsDeletedFalseOrderByNameAsc(tenant.getId()))
                .thenReturn(java.util.List.of(employee));
        when(rows.findAllByTenant_IdAndVendorEmployee_IdInAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                eq(tenant.getId()), eq(java.util.List.of(employee.getId())), any(), any()))
                .thenReturn(java.util.List.of(first, second));

        var result = service.listByDateRange(tenant, 1796063400000L, 1798741799999L, null, null, null);
        var days = new ObjectMapper().findAndRegisterModules().valueToTree(result).get(0).get("attendance");
        assertEquals("Chennai", days.get(0).get("address").asText());
        assertEquals(13.0827, days.get(0).get("lat").doubleValue());
        assertEquals(80.2707, days.get(0).get("lng").doubleValue());
        assertEquals("Tambaram", days.get(0).get("logoutAddress").asText());
        assertEquals(12.9, days.get(0).get("logoutLat").doubleValue());
        assertEquals(80.1, days.get(0).get("logoutLng").doubleValue());
        for (String field : java.util.List.of("address", "lat", "lng")) {
            assertTrue(days.get(1).get(field).isNull());
        }
    }

    @Test
    void rejectsPartialOrInvalidLocation() {
        assertThrows(ResponseStatusException.class, () -> service.clockOut(null, new DutyLocation(null, 1.0, null)));
        assertThrows(ResponseStatusException.class, () -> service.clockIn(null, new DutyLoginRequest(true, 1.0, null, null)));
        assertThrows(ResponseStatusException.class, () -> service.clockIn(null, new DutyLoginRequest(true, 91.0, 0.0, null)));
        assertThrows(ResponseStatusException.class, () -> service.clockIn(null, new DutyLoginRequest(true, 0.0, -181.0, null)));
        verifyNoInteractions(rows);
    }
}
