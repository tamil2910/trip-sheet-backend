package com.example.trip_sheet_backend.repositories;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.trip_sheet_backend.common.repositories.BaseRepository;
import com.example.trip_sheet_backend.models.Invoice;

public interface InvoiceRepository extends BaseRepository<Invoice, UUID> {
  List<Invoice> findByPurchaseOrder_IdAndIsDeletedFalseOrderByCreatedAtDesc(UUID purchaseOrderId);

  default Optional<Invoice> findLatestByPurchaseOrderId(UUID purchaseOrderId) {
    return findByPurchaseOrder_IdAndIsDeletedFalseOrderByCreatedAtDesc(purchaseOrderId).stream().findFirst();
  }

  @org.springframework.data.jpa.repository.Query("select i from Invoice i join i.purchaseOrder po "
      + "where i.isDeleted = false and po.isDeleted = false and po.tenant.id = :tenantId "
      + "and po.supplierVendor is not null order by i.createdAt desc")
  List<Invoice> findVendorInvoicesPayableBy(@org.springframework.data.repository.query.Param("tenantId") UUID tenantId);

  @org.springframework.data.jpa.repository.Query("select i from Invoice i join fetch i.purchaseOrder po "
      + "join fetch po.tenant buyer "
      + "where i.isDeleted = false and po.isDeleted = false and i.tenant.id = :vendorId "
      + "and po.tenant.id <> i.tenant.id and i.status <> com.example.trip_sheet_backend.models.Invoice.InvoiceStatus.CANCELLED "
      + "order by buyer.tenantName asc, i.invoiceDate asc")
  List<Invoice> findOutstandingInvoicesForVendor(@org.springframework.data.repository.query.Param("vendorId") UUID vendorId);

  @org.springframework.data.jpa.repository.Query("select i from Invoice i join fetch i.purchaseOrder po "
      + "join fetch po.tenant buyer "
      + "where i.isDeleted = false and po.isDeleted = false and i.tenant.id = :vendorId "
      + "and po.tenant.id <> i.tenant.id and i.status <> com.example.trip_sheet_backend.models.Invoice.InvoiceStatus.CANCELLED "
      + "and i.invoiceDate between :startDate and :endDate "
      + "and (:buyerId is null or buyer.id = :buyerId) "
      + "order by buyer.tenantName asc, i.invoiceDate asc")
  List<Invoice> findOutstandingInvoicesForVendorWithinPeriod(
      @org.springframework.data.repository.query.Param("vendorId") UUID vendorId,
      @org.springframework.data.repository.query.Param("buyerId") UUID buyerId,
      @org.springframework.data.repository.query.Param("startDate") Long startDate,
      @org.springframework.data.repository.query.Param("endDate") Long endDate);

  @org.springframework.data.jpa.repository.Query("select i from Invoice i join fetch i.tenant v "
      + "join fetch i.purchaseOrder po "
      + "where i.isDeleted = false and po.isDeleted = false and po.tenant.id = :buyerId "
      + "and (po.tenant.id <> i.tenant.id or po.ownerCumDriver is not null) "
      + "and i.status <> com.example.trip_sheet_backend.models.Invoice.InvoiceStatus.CANCELLED "
      + "order by v.tenantName asc, i.invoiceDate asc")
  List<Invoice> findOutstandingInvoicesForBuyer(
      @org.springframework.data.repository.query.Param("buyerId") UUID buyerId);

  @org.springframework.data.jpa.repository.Query("select i from Invoice i join fetch i.tenant v "
      + "join fetch i.purchaseOrder po "
      + "where i.isDeleted = false and po.isDeleted = false and po.tenant.id = :buyerId "
      + "and (po.tenant.id <> i.tenant.id or po.ownerCumDriver is not null) "
      + "and i.status <> com.example.trip_sheet_backend.models.Invoice.InvoiceStatus.CANCELLED "
      + "and i.invoiceDate between :startDate and :endDate "
      + "and (:vendorId is null or (po.ownerCumDriver is null and v.id = :vendorId)) "
      + "and (:supplierType is null or (:supplierType = 'VENDOR' and po.ownerCumDriver is null) "
      + "or (:supplierType = 'OWNER_CUM_DRIVER' and po.ownerCumDriver is not null)) "
      + "order by v.tenantName asc, i.invoiceDate asc")
  List<Invoice> findOutstandingInvoicesForBuyerWithinPeriod(
      @org.springframework.data.repository.query.Param("buyerId") UUID buyerId,
      @org.springframework.data.repository.query.Param("vendorId") UUID vendorId,
      @org.springframework.data.repository.query.Param("supplierType") String supplierType,
      @org.springframework.data.repository.query.Param("startDate") Long startDate,
      @org.springframework.data.repository.query.Param("endDate") Long endDate);
}
