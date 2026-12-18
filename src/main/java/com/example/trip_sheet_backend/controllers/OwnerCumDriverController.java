package com.example.trip_sheet_backend.controllers;

import com.example.trip_sheet_backend.dtos.OwnerCumDriverRequest;
import com.example.trip_sheet_backend.response_setups.ApiResponse;
import com.example.trip_sheet_backend.services.OwnerCumDriverService;
import com.example.trip_sheet_backend.services.OwnerCumDriverManagement;
import com.example.trip_sheet_backend.services.OwnerCumDriverManagement.*;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/owner-cum-drivers")
public class OwnerCumDriverController {
  private final OwnerCumDriverService service;
  private final OwnerCumDriverManagement management;

  @GetMapping
  @PreAuthorize("hasAuthority('CAN_READ_VEHICLEDRIVERMAPPING')")
  public ApiResponse<Page<Summary>> list(
      @RequestParam(required = false) Boolean active, @RequestParam(required = false) String search,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable, HttpServletRequest request) {
    return new ApiResponse<>(true, "Owner-cum-drivers fetched", management.list(active, search, pageable, request));
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAuthority('CAN_READ_VEHICLEDRIVERMAPPING')")
  public ApiResponse<Details> details(
      @PathVariable UUID id, HttpServletRequest request) {
    return new ApiResponse<>(true, "Owner-cum-driver fetched", management.details(id, request));
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAuthority('CAN_UPDATE_VEHICLEDRIVERMAPPING')")
  public ApiResponse<Details> update(
      @PathVariable UUID id, @Valid @RequestBody OwnerCumDriverRequest.Update body, HttpServletRequest request) {
    return new ApiResponse<>(true, "Owner-cum-driver updated", management.update(id, body, request));
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasAuthority('CAN_DELETE_VEHICLEDRIVERMAPPING')")
  public ApiResponse<Void> delete(
      @PathVariable UUID id, HttpServletRequest request) {
    management.delete(id, request);
    return new ApiResponse<>(true, "Owner-cum-driver deleted", null);
  }

  @PatchMapping("/{id}/status")
  @PreAuthorize("hasAuthority('CAN_UPDATE_VEHICLEDRIVERMAPPING')")
  public ApiResponse<Summary> status(
      @PathVariable UUID id, @Valid @RequestBody OwnerCumDriverRequest.Status body, HttpServletRequest request) {
    return new ApiResponse<>(true, "Owner-cum-driver status updated", management.status(id, body.active(), request));
  }

  @GetMapping("/{id}/rate-cards")
  @PreAuthorize("hasAuthority('CAN_READ_VEHICLEDRIVERMAPPING')")
  public ApiResponse<PackageView> rates(
      @PathVariable UUID id, HttpServletRequest request) {
    return new ApiResponse<>(true, "Owner duty rates fetched", management.rates(id, request));
  }

  @PutMapping("/{id}/rate-cards")
  @PreAuthorize("hasAuthority('CAN_UPDATE_VEHICLEDRIVERMAPPING')")
  public ApiResponse<PackageView> updateRates(
      @PathVariable UUID id, @Valid @RequestBody OwnerCumDriverRequest.Rates body, HttpServletRequest request) {
    return new ApiResponse<>(true, "Owner duty rates updated", management.updateRates(id, body.rateCardItems(), request));
  }

  @PostMapping("/{id}/convert-to-vendor-partner")
  @PreAuthorize("hasAuthority('CAN_UPDATE_VEHICLEDRIVERMAPPING') and hasAuthority('CAN_CREATE_TENANT')")
  public ApiResponse<Converted> convert(
      @PathVariable UUID id, @Valid @RequestBody OwnerCumDriverRequest.Conversion body, HttpServletRequest request) {
    return new ApiResponse<>(true, "Owner converted to vendor partner", management.convert(id, body, request));
  }

  @PostMapping("/add")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAuthority('CAN_CREATE_VEHICLEDRIVERMAPPING')")
  public ApiResponse<OwnerCumDriverService.Created> add(
      @Valid @RequestBody OwnerCumDriverRequest body, HttpServletRequest request) {
    return new ApiResponse<>(true, "Owner-cum-driver created successfully", service.create(body, request));
  }
}
