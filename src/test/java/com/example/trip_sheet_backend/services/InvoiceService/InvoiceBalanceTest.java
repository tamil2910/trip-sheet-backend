package com.example.trip_sheet_backend.services.InvoiceService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.example.trip_sheet_backend.models.Invoice;
import com.example.trip_sheet_backend.models.PurchaseOrder;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.repositories.InvoiceRepository;

class InvoiceBalanceTest {
    private final InvoiceRepository repository = mock(InvoiceRepository.class);
    private final InvoiceServiceImp service = new InvoiceServiceImp(repository);
    private final Tenant vendor = tenant(Tenant.TenantType.VENDOR);
    private final Tenant partner = tenant(Tenant.TenantType.VENDOR);
    private final Tenant organisation = tenant(Tenant.TenantType.ORGANISATION);

    private Tenant tenant(Tenant.TenantType type) {
        Tenant tenant = new Tenant();
        tenant.setId(UUID.randomUUID());
        tenant.setTenantType(type);
        return tenant;
    }

    private Invoice invoice(Tenant buyer, Tenant supplier, long balance) {
        PurchaseOrder order = new PurchaseOrder();
        order.setTenant(buyer);
        order.setSupplierVendor(supplier);
        order.setTotalAmount(BigDecimal.TEN);
        Invoice invoice = new Invoice();
        invoice.setTenant(supplier);
        invoice.setPurchaseOrder(order);
        invoice.setReceiptAppliedAmount(BigDecimal.valueOf(10 - balance));
        invoice.setCurrentPayableAmount(BigDecimal.valueOf(balance));
        return invoice;
    }

    @Test
    void separatesBuyerTypesAndKeepsReverseTransactionsIndependent() {
        when(repository.findOutstandingInvoicesForVendor(vendor.getId())).thenReturn(List.of(
                invoice(organisation, vendor, 7), invoice(partner, vendor, 3), invoice(partner, vendor, 2)));
        when(repository.findOutstandingInvoicesForBuyer(vendor.getId()))
                .thenReturn(List.of(invoice(vendor, partner, 4)));

        var result = service.getVendorOutstanding(vendor);
        assertEquals(1, result.getOrganisations().size());
        assertEquals(organisation.getId(), result.getOrganisations().getFirst().getOrganisationId());
        assertEquals(partner.getId(), result.getClientVendors().getFirst().getClientVendorId());
        assertEquals(2, result.getClientVendors().getFirst().getInvoices().size());
        assertEquals(BigDecimal.valueOf(7), result.getOrganisationOutstandingAmount());
        assertEquals(BigDecimal.valueOf(5), result.getClientVendorOutstandingAmount());
        assertEquals(BigDecimal.valueOf(12), result.getTotalOutstandingAmount());
        assertEquals(BigDecimal.valueOf(18), result.getTotalReceiptReceived());

        var payable = service.getOrganisationPayables(vendor);
        assertNull(payable.getOrganisationId());
        assertEquals(vendor.getId(), payable.getClientVendorId());
        assertEquals(partner.getId(), payable.getVendors().getFirst().getVendorId());
        assertEquals(BigDecimal.valueOf(4), payable.getTotalPayableAmount());
    }

    @Test
    void scopesFiltersToBuyerType() {
        when(repository.findOutstandingInvoicesForVendorWithinPeriod(vendor.getId(), partner.getId(), 1000L, 2999L))
                .thenReturn(List.of(invoice(partner, vendor, 6)));
        assertEquals(BigDecimal.valueOf(6), service.getVendorOutstandingTotalsForPeriod(
                vendor, 1L, 2L, null, partner.getId()).getTotalOutstandingAmount());
        assertEquals(BigDecimal.ZERO, service.getVendorOutstandingTotalsForPeriod(
                vendor, 1L, 2L, partner.getId(), null).getTotalOutstandingAmount());
        assertThrows(IllegalArgumentException.class, () -> service.getVendorOutstandingForPeriod(
                vendor, 1L, 2L, organisation.getId(), partner.getId()));
    }

    @Test
    void includesEveryMillisecondOfASingleSecond() {
        service.getVendorOutstandingForPeriod(vendor, 1796063400L, 1796063400L, null, null);
        verify(repository).findOutstandingInvoicesForVendorWithinPeriod(
                vendor.getId(), null, 1796063400000L, 1796063400999L);
    }

    @Test
    void filtersPayablesBySupplierAndInclusiveUnixSeconds() {
        when(repository.findOutstandingInvoicesForBuyerWithinPeriod(
                vendor.getId(), partner.getId(), 1796063400000L, 1798741799999L))
                .thenReturn(List.of(invoice(vendor, partner, 4)));
        var totals = service.getOrganisationPayableTotalsForPeriod(
                vendor, 1796063400L, 1798741799L, partner.getId());
        assertEquals(BigDecimal.valueOf(4), totals.getTotalPayableAmount());
    }

    @Test
    void organisationStillSeesSupplierPayables() {
        when(repository.findOutstandingInvoicesForBuyer(organisation.getId()))
                .thenReturn(List.of(invoice(organisation, vendor, 8)));
        var result = service.getOrganisationPayables(organisation);
        assertEquals(organisation.getId(), result.getOrganisationId());
        assertNull(result.getClientVendorId());
        assertEquals(BigDecimal.valueOf(8), result.getTotalPayableAmount());
    }
}
