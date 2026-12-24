package com.example.trip_sheet_backend.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

import com.example.trip_sheet_backend.dtos.AttendanceDtos.DriverAttendanceResponseDto;
import com.example.trip_sheet_backend.services.DriverAttendanceService;

class DriverDutyStatusTest {
    @ParameterizedTest
    @CsvSource({"false,,,false", "true,,,false", "true,1000,,true", "true,1000,2000,false"})
    void onlyOpenAttendanceIsOnDuty(boolean exists, Long in, Long out, boolean expected) {
        var service = mock(DriverAttendanceService.class);
        var controller = new DriverAttendanceController(service);
        var attendance = exists ? mock(DriverAttendanceResponseDto.class) : null;
        if (exists) {
            when(attendance.getClockInAt()).thenReturn(in);
            when(attendance.getClockOutAt()).thenReturn(out);
        }
        when(service.status(null)).thenReturn(attendance);
        var status = controller.dutyStatus(new MockHttpServletRequest()).getBody().getData();
        assertEquals(expected, status.isDutyLogin());
        assertSame(attendance, status.getAttendance());
    }
}
