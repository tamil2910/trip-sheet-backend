package com.example.trip_sheet_backend.controllers;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.trip_sheet_backend.dtos.TripDtos.PurchasedDutyAnalysisResponse;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.response_setups.ApiResponse;
import com.example.trip_sheet_backend.services.TripService.PurchasedDutyAnalysisService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/analytics/purchased-duties")
public class PurchasedDutyAnalysisController {

  private final PurchasedDutyAnalysisService analysisService;

  public PurchasedDutyAnalysisController(PurchasedDutyAnalysisService analysisService) {
    this.analysisService = analysisService;
  }

  @PreAuthorize("hasRole('ADMIN')")
  @GetMapping
  public ResponseEntity<ApiResponse<PurchasedDutyAnalysisResponse>> getAnalysis(
      @RequestParam Long startDate,
      @RequestParam Long endDate,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      HttpServletRequest request) {
    try {
      Tenant tenant = (Tenant) request.getAttribute("tenant");
      if (tenant == null || tenant.getTenantType() != Tenant.TenantType.VENDOR) {
        return ResponseEntity.badRequest().body(
            new ApiResponse<>(false, "Purchased-duty analysis is available to vendor tenants only", null));
      }
      PurchasedDutyAnalysisResponse result = analysisService.getAnalysis(
          tenant.getId(), startDate, endDate, page, size);
      return ResponseEntity.ok(new ApiResponse<>(true, "Purchased-duty analysis fetched", result));
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }
}
