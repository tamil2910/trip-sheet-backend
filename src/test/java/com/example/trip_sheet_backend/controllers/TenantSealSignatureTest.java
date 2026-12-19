package com.example.trip_sheet_backend.controllers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.server.ResponseStatusException;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.repositories.TenantRepository;
import com.example.trip_sheet_backend.services.RailwayBucketStorageService;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class TenantSealSignatureTest {
  @Test
  void updatesOnlyProvidedFieldsAndReturnsDownloadLinks() {
    UUID id = UUID.randomUUID();
    Tenant tenant = new Tenant();
    tenant.setSignatureUrl("s3://files/sig");
    TenantRepository repo = mock(TenantRepository.class);
    when(repo.findById(id)).thenReturn(Optional.of(tenant));
    RailwayBucketStorageService storage = mock(RailwayBucketStorageService.class);
    when(storage.storeSealSignatureImage("tenant-" + id + "-seal", "base64")).thenReturn("s3://files/seal");
    when(storage.sealSignatureDownloadUrl("s3://files/seal")).thenReturn("https://files/seal");
    var controller = new TenantSealSignatureController(repo, storage);
    controller.update(id, new TenantSealSignatureController.Update("base64", null, " Alice ", null));
    verify(repo).save(tenant);
    assertEquals("s3://files/seal", tenant.getSealUrl());
    assertEquals("s3://files/sig", tenant.getSignatureUrl());
    assertEquals("Alice", tenant.getSignatoryName());
    assertEquals("https://files/seal", controller.get(id).getData().sealUrl());
    controller.update(id, new TenantSealSignatureController.Update("", null, null, null));
    assertNull(tenant.getSealUrl());
  }

  @Test
  @SuppressWarnings("unchecked")
  void acceptsRawAndDataUriImagesAndRejectsPdf() {
    ObjectProvider<S3Client> clients = mock(ObjectProvider.class);
    ObjectProvider<S3Presigner> signers = mock(ObjectProvider.class);
    S3Client client = mock(S3Client.class);
    when(clients.getIfAvailable()).thenReturn(client);
    when(clients.getObject()).thenReturn(client);
    when(signers.getIfAvailable()).thenReturn(mock(S3Presigner.class));
    var storage = new RailwayBucketStorageService(clients, signers, "files");
    String png = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";
    assertTrue(storage.storeSealSignatureImage("seal", png).startsWith("s3://files/seal/"));
    assertTrue(storage.storeSealSignatureImage("sig", "data:image/png;base64," + png).endsWith(".png"));
    assertNull(storage.storeSealSignatureImage("sig", ""));
    assertThrows(ResponseStatusException.class, () -> storage.storeSealSignatureImage("sig", "JVBERi0xLjQ="));
  }
}
