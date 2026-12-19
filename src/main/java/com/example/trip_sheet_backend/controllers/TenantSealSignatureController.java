package com.example.trip_sheet_backend.controllers;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.repositories.TenantRepository;
import com.example.trip_sheet_backend.response_setups.ApiResponse;
import com.example.trip_sheet_backend.services.RailwayBucketStorageService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/tenants/seal-signature")
@RequiredArgsConstructor
public class TenantSealSignatureController {
  private final TenantRepository tenants;
  private final RailwayBucketStorageService storage;

  public record Update(String sealBase64, String signatureBase64,
      @Size(max = 255) String signatoryName, @Size(max = 255) String signatoryTitle) {}

  public record SealSignature(String sealUrl, String signatureUrl, String signatoryName, String signatoryTitle) {}

  @GetMapping
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('CAN_READ_TENANT')")
  public ApiResponse<SealSignature> get(@RequestAttribute("tenantId") UUID tenantId) {
    return response(findTenant(tenantId));
  }

  // Missing or null fields are unchanged. An empty string clears a field.
  @PatchMapping
  @PreAuthorize("hasRole('ADMIN')")
  public ApiResponse<SealSignature> update(@RequestAttribute("tenantId") UUID tenantId,
      @Valid @RequestBody Update input) {
    Tenant tenant = findTenant(tenantId);
    String prefix = "tenant-" + tenantId;
    if (input.sealBase64() != null) {
      tenant.setSealUrl(storage.storeSealSignatureImage(prefix + "-seal", input.sealBase64()));
    }
    if (input.signatureBase64() != null) {
      tenant.setSignatureUrl(storage.storeSealSignatureImage(prefix + "-signature", input.signatureBase64()));
    }
    if (input.signatoryName() != null) tenant.setSignatoryName(clean(input.signatoryName()));
    if (input.signatoryTitle() != null) tenant.setSignatoryTitle(clean(input.signatoryTitle()));
    ApiResponse<SealSignature> result = response(tenant);
    tenants.save(tenant);
    return result;
  }

  private static String clean(String value) {
    return value.isBlank() ? null : value.strip();
  }

  private Tenant findTenant(UUID id) {
    return tenants.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tenant not found"));
  }

  private ApiResponse<SealSignature> response(Tenant tenant) {
    return new ApiResponse<>(true, "Tenant seal and signature", new SealSignature(
        storage.sealSignatureDownloadUrl(tenant.getSealUrl()), storage.sealSignatureDownloadUrl(tenant.getSignatureUrl()),
        tenant.getSignatoryName(), tenant.getSignatoryTitle()));
  }
}
