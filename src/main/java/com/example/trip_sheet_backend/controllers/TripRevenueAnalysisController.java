package com.example.trip_sheet_backend.controllers;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.trip_sheet_backend.dtos.TripDtos.TripRevenueAnalysisResponse;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.response_setups.ApiResponse;
import com.example.trip_sheet_backend.services.TripService.TripRevenueAnalysisService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/analytics/revenue")
public class TripRevenueAnalysisController {

  private final TripRevenueAnalysisService revenueAnalysisService;

  public TripRevenueAnalysisController(TripRevenueAnalysisService revenueAnalysisService) {
    this.revenueAnalysisService = revenueAnalysisService;
  }

  @PreAuthorize("hasRole('ADMIN')")
  @GetMapping
  public ResponseEntity<ApiResponse<TripRevenueAnalysisResponse>> getRevenue(
      @RequestParam Long startDate,
      @RequestParam Long endDate,
      @RequestParam(required = false) UUID organisationId,
      @RequestParam(required = false) UUID vendorId,
      @RequestParam(required = false) UUID driverId,
      @RequestParam(required = false) UUID vehicleId,
      HttpServletRequest request) {
    try {
      Tenant tenant = (Tenant) request.getAttribute("tenant");
      if (tenant == null || tenant.getTenantType() != Tenant.TenantType.VENDOR) {
        return ResponseEntity.badRequest().body(
            new ApiResponse<>(false, "Revenue analysis is available to vendor tenants only", null));
      }

      TripRevenueAnalysisResponse result = revenueAnalysisService.getRevenue(
          tenant.getId(), startDate, endDate, organisationId, vendorId, driverId, vehicleId);
      return ResponseEntity.ok(new ApiResponse<>(true, "Revenue analysis fetched", result));
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }
}
