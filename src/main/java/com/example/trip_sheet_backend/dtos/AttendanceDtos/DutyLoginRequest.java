package com.example.trip_sheet_backend.dtos.AttendanceDtos;

public record DutyLoginRequest(Boolean isDutyLogin, Double lat, Double lng, String address) {
    public void validateLocation() {
        new DutyLocation(lat, lng, address).validateLocation();
    }
}
