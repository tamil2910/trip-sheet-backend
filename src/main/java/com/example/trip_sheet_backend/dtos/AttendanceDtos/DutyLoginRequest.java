package com.example.trip_sheet_backend.dtos.AttendanceDtos;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public record DutyLoginRequest(Boolean isDutyLogin, Double lat, Double lng, String address) {
    public void validateLocation() {
        if ((lat == null) != (lng == null) || (lat != null &&
                (!Double.isFinite(lat) || Math.abs(lat) > 90 || !Double.isFinite(lng) || Math.abs(lng) > 180))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Provide both lat (-90 to 90) and lng (-180 to 180), or omit both");
        }
    }
}
