package com.example.trip_sheet_backend.services.TripBillingService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.BeanUtils;

import com.example.trip_sheet_backend.models.DutyType;
import com.example.trip_sheet_backend.models.PurchaseOrder;
import com.example.trip_sheet_backend.models.PurchaseOrderNumberRule;
import com.example.trip_sheet_backend.models.Tax;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripCharges;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot;
import com.example.trip_sheet_backend.models.TripDelegationFinancialSnapshot.CalculationStatus;
import com.example.trip_sheet_backend.models.TripSummary;
import com.example.trip_sheet_backend.models.VendorOrganisation;
import com.example.trip_sheet_backend.models.VendorOrganisationRateCard;
import com.example.trip_sheet_backend.models.VendorPartner;
import com.example.trip_sheet_backend.models.VendorPartnerRateCard;
import com.example.trip_sheet_backend.models.VendorDelegationHistory;
import com.example.trip_sheet_backend.models.ratecardpackage.RateCardPackage;
import com.example.trip_sheet_backend.repositories.PurchaseOrderRepository;
import com.example.trip_sheet_backend.repositories.PurchaseOrderNumberRuleRepository;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.repositories.TripChargesRepository;
import com.example.trip_sheet_backend.repositories.TripDelegationFinancialSnapshotRepository;
import com.example.trip_sheet_backend.repositories.TripSummaryRepository;
import com.example.trip_sheet_backend.repositories.TenantRepository;
import com.example.trip_sheet_backend.repositories.VendorOrganisationRateCardRepository;
import com.example.trip_sheet_backend.repositories.VendorOrganisationRepository;
import com.example.trip_sheet_backend.repositories.VendorPartnerRateCardRepository;
import com.example.trip_sheet_backend.repositories.VendorPartnerRepository;
import com.example.trip_sheet_backend.repositories.VendorDelegationHistoryRepository;
import com.example.trip_sheet_backend.repositories.RateCardPackageRepository;
import com.example.trip_sheet_backend.services.TripService.TripDelegationFinancialSnapshotSyncService;

@Service
public class TripBillingService {

  @org.springframework.beans.factory.annotation.Value("${billing.local.dispatch-radius-km:50}")
  private double dispatchRadiusKm = 50;

  private static final Logger log = LoggerFactory.getLogger(TripBillingService.class);

  private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
  private static final ZoneId BUSINESS_TIME_ZONE = ZoneId.of("Asia/Kolkata");
  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

  private final PurchaseOrderRepository purchaseOrderRepository;
  private final PurchaseOrderNumberRuleRepository purchaseOrderNumberRuleRepository;
  private final TripSummaryRepository tripSummaryRepository;
  private final TenantRepository tenantRepository;
  private final TripRepository tripRepository;
  private final TripChargesRepository tripChargesRepository;
  private final VendorOrganisationRepository vendorOrganisationRepository;
  private final VendorOrganisationRateCardRepository vendorOrganisationRateCardRepository;
  private final VendorPartnerRepository vendorPartnerRepository;
  private final VendorPartnerRateCardRepository vendorPartnerRateCardRepository;
  private final VendorDelegationHistoryRepository vendorDelegationHistoryRepository;
  private final TripDelegationFinancialSnapshotRepository delegationFinancialSnapshotRepository;
  private final TripDelegationFinancialSnapshotSyncService delegationFinancialSnapshotSyncService;
  private final RateCardPackageRepository rateCardPackageRepository;

  public TripBillingService(
      PurchaseOrderRepository purchaseOrderRepository,
      PurchaseOrderNumberRuleRepository purchaseOrderNumberRuleRepository,
      TripSummaryRepository tripSummaryRepository,
      TenantRepository tenantRepository,
      TripRepository tripRepository,
      TripChargesRepository tripChargesRepository,
      VendorOrganisationRepository vendorOrganisationRepository,
      VendorOrganisationRateCardRepository vendorOrganisationRateCardRepository,
      VendorPartnerRepository vendorPartnerRepository,
      VendorPartnerRateCardRepository vendorPartnerRateCardRepository,
      VendorDelegationHistoryRepository vendorDelegationHistoryRepository,
      RateCardPackageRepository rateCardPackageRepository,
      TripDelegationFinancialSnapshotRepository delegationFinancialSnapshotRepository,
      TripDelegationFinancialSnapshotSyncService delegationFinancialSnapshotSyncService
  ) {
    this.purchaseOrderRepository = purchaseOrderRepository;
    this.purchaseOrderNumberRuleRepository = purchaseOrderNumberRuleRepository;
    this.tripSummaryRepository = tripSummaryRepository;
    this.tenantRepository = tenantRepository;
    this.tripRepository = tripRepository;
    this.tripChargesRepository = tripChargesRepository;
    this.vendorOrganisationRepository = vendorOrganisationRepository;
    this.vendorOrganisationRateCardRepository = vendorOrganisationRateCardRepository;
    this.vendorPartnerRepository = vendorPartnerRepository;
    this.vendorPartnerRateCardRepository = vendorPartnerRateCardRepository;
    this.vendorDelegationHistoryRepository = vendorDelegationHistoryRepository;
    this.rateCardPackageRepository = rateCardPackageRepository;
    this.delegationFinancialSnapshotRepository = delegationFinancialSnapshotRepository;
    this.delegationFinancialSnapshotSyncService = delegationFinancialSnapshotSyncService;
  }

  @Transactional(rollbackFor = Exception.class)
  public TripDelegationFinancialSnapshot createDelegationFinancialSnapshot(
      Trip trip, VendorDelegationHistory delegation) {
    if (trip == null || delegation == null || delegation.getId() == null
        || delegation.getFromVendor() == null || delegation.getToVendor() == null) {
      throw new IllegalArgumentException("Trip and complete vendor delegation are required");
    }

    List<VendorDelegationHistory> history = vendorDelegationHistoryRepository
        .findByTrip_IdAndIsDeletedFalseOrderByDelegatedAtAscCreatedAtAsc(trip.getId());
    int delegationIndex = -1;
    for (int i = 0; i < history.size(); i++) {
      if (delegation.getId().equals(history.get(i).getId())) {
        delegationIndex = i;
        break;
      }
    }

    if (delegationIndex < 0) {
      throw new IllegalStateException("Saved delegation was not found in trip history");
    }

    PricingContext receivableContext;
    if (delegationIndex == 0) {
      receivableContext = trip.getClientVendor() != null
          ? resolveAssociateCustomerPricingContext(trip, delegation.getFromVendor())
          : resolveOrganisationPricingContext(trip, delegation.getFromVendor());
    } else {
      VendorDelegationHistory previous = history.get(delegationIndex - 1);
      receivableContext = resolvePartnerPricingContext(trip, previous.getFromVendor(), previous.getToVendor());
    }
    PricingContext payableContext = resolvePartnerPricingContext(
        trip, delegation.getFromVendor(), delegation.getToVendor());

    TripDelegationFinancialSnapshot snapshot = delegationFinancialSnapshotRepository
        .findByDelegationHistory_Id(delegation.getId())
        .orElseGet(TripDelegationFinancialSnapshot::new);
    snapshot.setDelegationHistory(delegation);
    snapshot.setReportingVendor(delegation.getFromVendor());
    snapshot.setTripStartDate(trip.getStartDate());
    snapshot.setCurrencyCode("INR");
    snapshot.setReceivableRateSnapshot(serializeRateSnapshot(receivableContext));
    snapshot.setPayableRateSnapshot(serializeRateSnapshot(payableContext));
    snapshot.setCalculationStatus(CalculationStatus.PENDING_COMPLETION);
    snapshot.setCalculationNote(null);
    snapshot.setCalculatedAt(null);
    return delegationFinancialSnapshotRepository.save(snapshot);
  }

  @Transactional(rollbackFor = Exception.class)
  public void finalizeDelegationFinancialSnapshots(UUID tripId) {
    if (tripId == null) {
      throw new IllegalArgumentException("Trip id is required to finalize delegation financial snapshots");
    }
    List<VendorDelegationHistory> delegations = vendorDelegationHistoryRepository
        .findByTrip_IdAndIsDeletedFalseOrderByDelegatedAtAscCreatedAtAsc(tripId);
    if (delegations.isEmpty()) {
      return;
    }

    Trip trip = delegations.get(0).getTrip();
    TripSummary tripSummary = tripSummaryRepository.findByTripId_Id(tripId)
        .orElseThrow(() -> new IllegalStateException("Trip summary is required to finalize delegation amounts"));
    List<PurchaseOrder> purchaseOrders = purchaseOrderRepository
        .findByTripSummary_IdAndIsDeletedFalse(tripSummary.getId());
    Tenant client = trip.getClientVendor() != null ? trip.getClientVendor()
        : trip.getOrganisation() != null ? trip.getOrganisation() : trip.getTenant();
    UUID originatingVendorId = delegations.get(0).getFromVendor().getId();
    PurchaseOrder clientOrder = purchaseOrders.stream()
        .filter(order -> order.getTenant() != null && client != null
            && client.getId().equals(order.getTenant().getId()))
        .filter(order -> order.getSupplierVendor() != null
            && originatingVendorId.equals(order.getSupplierVendor().getId()))
        .findFirst()
        .orElse(null);

    if (clientOrder == null || clientOrder.getTotalAmount() == null) {
      markSnapshotsUnavailable(delegations, "Client-side billed amount is not available");
      return;
    }

    Map<UUID, PurchaseOrder> receivableOrderByVendor = new java.util.HashMap<>();
    receivableOrderByVendor.put(originatingVendorId, clientOrder);
    List<PurchaseOrder> orders = purchaseOrders;
    for (VendorDelegationHistory delegation : delegations) {
      TripDelegationFinancialSnapshot snapshot = delegationFinancialSnapshotRepository
          .findByDelegationHistory_Id(delegation.getId()).orElse(null);
      if (snapshot == null) {
        log.warn("No financial snapshot exists for delegation {} on trip {}", delegation.getId(), tripId);
        continue;
      }

      PurchaseOrder payableOrder = orders.stream()
          .filter(order -> order.getTenant() != null
              && delegation.getFromVendor().getId().equals(order.getTenant().getId()))
          .filter(order -> order.getSupplierVendor() != null
              && delegation.getToVendor().getId().equals(order.getSupplierVendor().getId()))
          .findFirst()
          .orElse(null);
      if (payableOrder == null || payableOrder.getTotalAmount() == null) {
        markUnavailable(snapshot, "Partner payable amount is not available");
        delegationFinancialSnapshotRepository.save(snapshot);
        continue;
      }

      PurchaseOrder receivableOrder = receivableOrderByVendor.getOrDefault(
          delegation.getFromVendor().getId(), clientOrder);
      BigDecimal receivable = scaleCurrency(receivableOrder.getTotalAmount());
      BigDecimal payable = scaleCurrency(payableOrder.getTotalAmount());
      snapshot.setReceivablePurchaseOrder(receivableOrder);
      snapshot.setPayablePurchaseOrder(payableOrder);
      snapshot.setReceivableAmount(receivable);
      snapshot.setPayableAmount(payable);
      snapshot.setRetainedAmount(scaleCurrency(receivable.subtract(payable)));
      snapshot.setCalculationStatus(CalculationStatus.CALCULATED);
      snapshot.setCalculationNote(null);
      snapshot.setCalculatedAt(System.currentTimeMillis());
      delegationFinancialSnapshotRepository.save(snapshot);
      receivableOrderByVendor.put(delegation.getToVendor().getId(), payableOrder);
    }
  }

  private void markSnapshotsUnavailable(List<VendorDelegationHistory> delegations, String note) {
    for (VendorDelegationHistory delegation : delegations) {
      delegationFinancialSnapshotRepository.findByDelegationHistory_Id(delegation.getId())
          .ifPresent(snapshot -> {
            markUnavailable(snapshot, note);
            delegationFinancialSnapshotRepository.save(snapshot);
          });
    }
  }

  private void markUnavailable(TripDelegationFinancialSnapshot snapshot, String note) {
    snapshot.setCalculationStatus(CalculationStatus.RATE_UNAVAILABLE);
    snapshot.setCalculationNote(note);
    snapshot.setReceivablePurchaseOrder(null);
    snapshot.setPayablePurchaseOrder(null);
    snapshot.setReceivableAmount(null);
    snapshot.setPayableAmount(null);
    snapshot.setRetainedAmount(null);
    snapshot.setCalculatedAt(null);
  }

  // Older delegation snapshots only stored the rate-card reference.
  private LocalBilling readLocalBilling(JsonNode values, String id) throws JsonProcessingException {
    if (values.has("localBilling")) {
      return OBJECT_MAPPER.treeToValue(values.get("localBilling"), LocalBilling.class);
    }
    if (id == null) return null;
    UUID cardId = UUID.fromString(id);
    return "VENDOR_ORGANISATION".equals(textValue(values, "rateCardType"))
        ? vendorOrganisationRateCardRepository.findById(cardId)
            .map(card -> LocalBilling.from(card.getVendorOrganisation(), card.getDutyType())).orElse(null)
        : vendorPartnerRateCardRepository.findById(cardId)
            .map(card -> LocalBilling.from(card.getVendorPartner(), card.getDutyType())).orElse(null);
  }

  private String serializeRateSnapshot(PricingContext context) {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("localBilling", context.localBilling());
    values.put("rateCardId", context.rateCardId());
    values.put("rateCardType", context.rateCardType());
    values.put("baseFare", context.baseFare());
    values.put("extraKmCharge", context.extraKmCharge());
    values.put("extraHrCharge", context.extraHrCharge());
    values.put("dailyAllowanceCharge", context.dailyAllowanceCharge());
    values.put("earlyAllowanceCharge", context.earlyAllowanceCharge());
    values.put("lateAllowanceCharge", context.lateAllowanceCharge());
    values.put("hourlyAllowanceCharge", context.hourlyAllowanceCharge());
    values.put("isHourlyAllowance", context.isHourlyAllowance());
    values.put("earlyAllowanceEndTime", context.earlyAllowanceEndTime() == null
        ? null : context.earlyAllowanceEndTime().toString());
    values.put("lateAllowanceStartTime", context.lateAllowanceStartTime() == null
        ? null : context.lateAllowanceStartTime().toString());
    values.put("allowanceCutOffHrs", context.allowanceCutOffHrs());
    values.put("noOfDaysHourCutoff", context.noOfDaysHourCutoff());
    values.put("dutyType", context.dutyType() == null ? null : context.dutyType().name());
    values.put("taxes", Map.of(
        "cgst", Objects.requireNonNullElse(context.taxRates().cgstPercentage(), ZERO),
        "sgst", Objects.requireNonNullElse(context.taxRates().sgstPercentage(), ZERO),
        "igst", Objects.requireNonNullElse(context.taxRates().igstPercentage(), ZERO)));
    values.put("rateCardPackageName", context.rateCardPackageName());
    values.put("dutyTypeName", context.dutyTypeName());
    values.put("notes", context.notes());
    try {
      return OBJECT_MAPPER.writeValueAsString(values);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Unable to serialize delegation rate-card snapshot", ex);
    }
  }

  private PricingContext pricingContextFromSnapshot(String json, Tenant billTo, Tenant supplier) {
    if (json == null || json.isBlank()) {
      throw new IllegalStateException("Delegation rate-card snapshot is missing");
    }
    try {
      JsonNode values = OBJECT_MAPPER.readTree(json);
      JsonNode taxes = values.path("taxes");
      String dutyType = textValue(values, "dutyType");
      String rateCardId = textValue(values, "rateCardId");
      return new PricingContext(
          billTo,
          supplier,
          decimalValue(values, "baseFare"),
          decimalValue(values, "extraKmCharge"),
          decimalValue(values, "extraHrCharge"),
          decimalValue(values, "dailyAllowanceCharge"),
          decimalValue(values, "earlyAllowanceCharge"),
          decimalValue(values, "lateAllowanceCharge"),
          decimalValue(values, "hourlyAllowanceCharge"),
          values.path("isHourlyAllowance").asBoolean(false),
          timeValue(values, "earlyAllowanceEndTime"),
          timeValue(values, "lateAllowanceStartTime"),
          integerValue(values, "allowanceCutOffHrs"),
          integerValue(values, "noOfDaysHourCutoff"),
          dutyType == null ? null : DutyType.typeDuty.valueOf(dutyType),
          new TaxRateSummary(
              decimalValue(taxes, "cgst"),
              decimalValue(taxes, "sgst"),
              decimalValue(taxes, "igst")),
          textValue(values, "dutyTypeName"),
          textValue(values, "rateCardPackageName"),
          textValue(values, "notes"),
          rateCardId == null ? null : UUID.fromString(rateCardId),
          textValue(values, "rateCardType"), readLocalBilling(values, rateCardId));
    } catch (JsonProcessingException | IllegalArgumentException ex) {
      throw new IllegalStateException("Unable to read delegation rate-card snapshot", ex);
    }
  }

  private BigDecimal decimalValue(JsonNode values, String field) {
    JsonNode value = values.get(field);
    return value == null || value.isNull() ? null : value.decimalValue();
  }

  private Integer integerValue(JsonNode values, String field) {
    JsonNode value = values.get(field);
    return value == null || value.isNull() ? null : value.intValue();
  }

  private String textValue(JsonNode values, String field) {
    JsonNode value = values.get(field);
    return value == null || value.isNull() ? null : value.asText();
  }

  private LocalTime timeValue(JsonNode values, String field) {
    String value = textValue(values, field);
    return value == null ? null : LocalTime.parse(value);
  }

  @Transactional(rollbackFor = Exception.class)
  public List<PurchaseOrder> generatePurchaseOrdersForTrip(UUID tripId) {
    if (tripId == null) {
      throw new RuntimeException("Trip is required for billing");
    }

    Trip trip = tripRepository.findById(tripId)
        .orElseThrow(() -> new RuntimeException("Trip not found for billing"));

    TripSummary tripSummary = tripSummaryRepository.findByTripId_Id(trip.getId())
        .orElseThrow(() -> new RuntimeException("Trip summary not found for billing"));

    // The client-side PO belongs to the original vendor, not the final executor.
    List<VendorDelegationHistory> delegations = vendorDelegationHistoryRepository
        .findByTrip_IdAndIsDeletedFalseOrderByDelegatedAtAscCreatedAtAsc(trip.getId());
    Tenant purchaseOrderVendor = resolveOriginalBookingVendor(trip);
    TripDelegationFinancialSnapshot firstSnapshot = delegations.isEmpty() ? null
        : delegationFinancialSnapshotRepository
            .findByDelegationHistory_Id(delegations.get(0).getId()).orElse(null);
    PricingContext pricingContext = firstSnapshot != null
        ? pricingContextFromSnapshot(firstSnapshot.getReceivableRateSnapshot(),
            trip.getClientVendor() != null ? trip.getClientVendor() : trip.getOrganisation(),
            purchaseOrderVendor)
        : trip.getClientVendor() != null
            ? resolveAssociateCustomerPricingContext(trip, purchaseOrderVendor)
            : resolveOrganisationPricingContext(trip, purchaseOrderVendor);
    ChargeSnapshot chargeSnapshot = buildChargeSnapshot(tripSummary, pricingContext);

    PurchaseOrder existing = purchaseOrderRepository.findByTripSummary_IdAndIsDeletedFalse(tripSummary.getId())
        .stream().filter(po -> po.getOwnerCumDriver() == null && po.getTenant() != null
            && Objects.equals(po.getTenant().getId(), pricingContext.billTo().getId()))
        .findFirst().orElse(null);
    if (existing != null) {
      // Keep an already-correct PO idempotent, but repair legacy POs that were
      // generated against the executing partner before this vendor/original
      // organisation distinction was introduced.
      if (Objects.equals(existing.getSupplierName(), pricingContext.supplier().getTenantName())) {
        return List.of();
      }
      PurchaseOrder corrected = buildPurchaseOrder(trip, tripSummary, pricingContext, chargeSnapshot);
      BeanUtils.copyProperties(corrected, existing,
          "id", "createdAt", "updatedAt", "deletedAt", "createdBy", "updatedBy", "deletedBy",
          "isDeleted", "allocations", "combinedPurchaseOrder", "tenant", "tripSummary");
      existing.setTripSummary(tripSummary);
      existing.setStatus(PurchaseOrder.PurchaseOrderStatus.GENERATED);
      return List.of(purchaseOrderRepository.save(existing));
    }

    PurchaseOrder purchaseOrder = buildPurchaseOrder(trip, tripSummary, pricingContext, chargeSnapshot);
    return List.of(purchaseOrderRepository.save(purchaseOrder));
  }

  /** Validates that the authenticated vendor may create a client trip for this associated customer. */
  @Transactional(readOnly = true)
  public Tenant resolveAssociateCustomer(Tenant primaryVendor, UUID associateCustomerId) {
    return resolveAssociateCustomerPartner(primaryVendor, associateCustomerId).getPartnerVendor();
  }

  @Transactional(readOnly = true)
  public VendorPartner resolveAssociateCustomerPartner(Tenant primaryVendor, UUID associateCustomerId) {
    if (primaryVendor == null || primaryVendor.getTenantType() != Tenant.TenantType.VENDOR || associateCustomerId == null) {
      throw new RuntimeException("A vendor and associateCustomerId are required");
    }
    Tenant associateCustomer = tenantRepository.findById(associateCustomerId)
        .orElseThrow(() -> new RuntimeException("Associate customer not found"));
    if (associateCustomer.getTenantType() != Tenant.TenantType.VENDOR) {
      throw new RuntimeException("Associate customer must be a vendor");
    }
    VendorPartner relationship = vendorPartnerRepository
        .findByPrimaryVendorAndPartnerVendor(primaryVendor, associateCustomer)
        .filter(link -> !Boolean.TRUE.equals(link.getIsDeleted()))
        .filter(link -> !Boolean.FALSE.equals(link.getIsActive()))
        .filter(link -> Boolean.TRUE.equals(link.getIsAssociateCustomer()))
        .orElseThrow(() -> new RuntimeException("Vendor is not linked to this associate customer"));
    return relationship;
  }

  private Tenant resolveOriginalBookingVendor(Trip trip) {
    List<VendorDelegationHistory> history = vendorDelegationHistoryRepository
        .findByTrip_IdAndIsDeletedFalseOrderByDelegatedAtAscCreatedAtAsc(trip.getId());
    if (!history.isEmpty() && history.get(0).getFromVendor() != null) {
      return history.get(0).getFromVendor();
    }
    if (trip.getAssignedByVendor() != null && trip.getAssignedByVendor().getId() != null) {
      return trip.getAssignedByVendor();
    }
    return trip.getVendor();
  }

  /**
   * Creates a payable for each direct delegation only.  A->B never receives
   * information about C/D: every record contains only its payer and payee.
   * Missing or unapproved rate cards intentionally leave that hop unbilled.
   */
  @Transactional(rollbackFor = Exception.class)
  public List<PurchaseOrder> generateDelegatedPurchaseOrdersForTrip(UUID tripId) {
    if (tripId == null) {
      throw new RuntimeException("Trip is required for purchase invoice billing");
    }
    Trip trip = tripRepository.findById(tripId)
        .orElseThrow(() -> new RuntimeException("Trip not found for purchase invoice billing"));
    TripSummary tripSummary = tripSummaryRepository.findByTripId_Id(tripId)
        .orElseThrow(() -> new RuntimeException("Trip summary not found for purchase invoice billing"));

    List<VendorDelegationHistory> delegations = vendorDelegationHistoryRepository
        .findByTrip_IdAndIsDeletedFalseOrderByDelegatedAtAscCreatedAtAsc(tripId);
    if (delegations.isEmpty()) {
      return List.of();
    }

    // The originating vendor's revenue is the PO value.  Downstream vendors'
    // revenue is the payable generated by the immediately previous valid hop.
    BigDecimal originatingRevenue = purchaseOrderRepository.findByTripSummary_IdAndIsDeletedFalse(tripSummary.getId())
        .stream().filter(po -> po.getOwnerCumDriver() == null)
        .map(PurchaseOrder::getTotalAmount).filter(Objects::nonNull).findFirst().orElse(ZERO);
    Map<UUID, BigDecimal> receivableByVendor = new java.util.HashMap<>();
    List<PurchaseOrder> generated = new java.util.ArrayList<>();

    for (VendorDelegationHistory delegation : delegations) {
      if (delegation.getId() == null || delegation.getFromVendor() == null || delegation.getToVendor() == null
          || delegation.getFromVendor().getId() == null || delegation.getToVendor().getId() == null) {
        continue;
      }
      boolean purchaseOrderExists = purchaseOrderRepository.findByTripSummary_IdAndIsDeletedFalse(tripSummary.getId()).stream()
          .anyMatch(order -> Objects.equals(order.getTenant() == null ? null : order.getTenant().getId(), delegation.getFromVendor().getId())
              && Objects.equals(order.getSupplierVendor() == null ? null : order.getSupplierVendor().getId(), delegation.getToVendor().getId()));
      if (purchaseOrderExists) continue;
      try {
        TripDelegationFinancialSnapshot financialSnapshot = delegationFinancialSnapshotRepository
            .findByDelegationHistory_Id(delegation.getId()).orElse(null);
        PricingContext context = financialSnapshot != null
            ? pricingContextFromSnapshot(financialSnapshot.getPayableRateSnapshot(),
                delegation.getFromVendor(), delegation.getToVendor())
            : resolvePartnerPricingContext(trip, delegation.getFromVendor(), delegation.getToVendor());
        ChargeSnapshot charges = buildChargeSnapshot(tripSummary, context);
        PurchaseOrder pricingSnapshot = buildPurchaseOrder(trip, tripSummary, context, charges);
        // This is Vendor B's real PO.  Vendor A is the buyer/owner while B is
        // the supplier, so B can see and approve it in /purchase-orders.
        pricingSnapshot.setTenant(delegation.getFromVendor());
        PurchaseOrder vendorPurchaseOrder = purchaseOrderRepository.save(pricingSnapshot);
        BigDecimal payable = scaleCurrency(pricingSnapshot.getTotalAmount());
        BigDecimal receivable = receivableByVendor.getOrDefault(delegation.getFromVendor().getId(), originatingRevenue);

        generated.add(vendorPurchaseOrder);
        receivableByVendor.put(delegation.getToVendor().getId(), payable);
      } catch (RuntimeException ex) {
        // A missing rate card on one hop must not block later independent hops.
        log.info("Skipping purchase invoice for delegation {} -> {} on trip {}: {}",
            delegation.getFromVendor().getId(), delegation.getToVendor().getId(), tripId, ex.getMessage());
      }
    }
    return generated;
  }

  /** Independent of client pricing and delegation. The executing vendor issues the PO. */
  @Transactional(rollbackFor = Exception.class)
  public void generateOwnerCumDriverPurchaseOrder(UUID tripId) {
    Trip trip = tripRepository.findById(tripId).orElseThrow();
    Tenant vendor = trip.getVendor();
    if (trip.getTripStatus() != Trip.TripStatus.COMPLETED || vendor == null
        || trip.getDriver() == null || trip.getVehicle() == null) return;

    RateCardPackage pkg = rateCardPackageRepository.findOwnerPackage(
        vendor.getId(), trip.getDriver().getId(), trip.getVehicle().getId()).orElse(null);
    if (pkg == null) return;
    TripSummary summary = tripSummaryRepository.findByTripId_Id(tripId).orElseThrow();
    if (purchaseOrderRepository.findByTripSummary_IdAndIsDeletedFalse(summary.getId())
        .stream().anyMatch(po -> po.getOwnerCumDriver() != null)) return;

    DutyType duty = trip.getDutyType();
    var rate = pkg.getItems().stream()
        .filter(item -> !Boolean.TRUE.equals(item.getIsDeleted()) && item.getOwnerDutyType() != null
            && duty != null && item.getOwnerDutyType().getId().equals(duty.getId()))
        .findFirst().orElseThrow(() -> new IllegalStateException("No matching owner duty rate for trip " + tripId));
    // Owner rates contain no allowance or tax configuration. Never copy client taxes.
    PricingContext context = new PricingContext(vendor, vendor, rate.getBaseFare(),
        rate.getExtraKmCharges(), rate.getExtraHrCharges(), ZERO, ZERO, ZERO, ZERO,
        false, null, null, null, null, duty.getTypeOfDuty(), new TaxRateSummary(ZERO, ZERO, ZERO),
        duty.getName(), pkg.getName(), "Owner-cum-driver payable", rate.getId(), "OWNER_CUM_DRIVER", null);
    PurchaseOrder order = buildPurchaseOrder(trip, summary, context, buildChargeSnapshot(summary, context));
    order.setTenant(vendor);
    order.setSupplierVendor(null);
    order.setOwnerCumDriver(pkg.getOwnerCumDriver());
    order.setSupplierName(trip.getDriver().getFullName());
    var account = trip.getDriver().getAccount();
    order.setSupplierPhone(account == null ? null : account.getPhone());
    order.setSupplierAddress(null);
    purchaseOrderRepository.save(order);
  }

  /** Refreshes reimbursable trip charges on all active, non-invoiced POs for a trip. */
  @Transactional(rollbackFor = Exception.class)
  public void refreshTripChargesOnPurchaseOrder(UUID tripId) {
    if (tripId == null) {
      return;
    }

    TripSummary tripSummary = tripSummaryRepository.findByTripId_Id(tripId).orElse(null);
    if (tripSummary == null) {
      return;
    }

    List<PurchaseOrder> purchaseOrders = purchaseOrderRepository
        .findByTripSummary_IdAndIsDeletedFalse(tripSummary.getId());
    if (purchaseOrders.isEmpty()) {
      return;
    }

    List<TripCharges> tripCharges = tripChargesRepository.findByTrip_IdAndIsDeletedFalse(tripId);
    BigDecimal tollTotal = ZERO;
    BigDecimal parkingTotal = ZERO;
    BigDecimal otherTotal = ZERO;
    for (TripCharges charge : tripCharges) {
      if (charge == null || charge.getAmount() == null || charge.getType() == null) {
        continue;
      }
      BigDecimal amount = scaleCurrency(BigDecimal.valueOf(charge.getAmount()));
      switch (charge.getType()) {
        case Toll -> tollTotal = tollTotal.add(amount);
        case Parking -> parkingTotal = parkingTotal.add(amount);
        case Other -> otherTotal = otherTotal.add(amount);
      }
    }

    for (PurchaseOrder purchaseOrder : purchaseOrders) {
      if (purchaseOrder.getStatus() == PurchaseOrder.PurchaseOrderStatus.INVOICED) {
        continue;
      }
      applyReimbursableCharges(purchaseOrder, tollTotal, parkingTotal, otherTotal);
      PurchaseOrder savedPurchaseOrder = purchaseOrderRepository.save(purchaseOrder);
      delegationFinancialSnapshotSyncService.refreshForPurchaseOrder(savedPurchaseOrder);
    }
  }

  private void applyReimbursableCharges(
      PurchaseOrder purchaseOrder,
      BigDecimal tollTotal,
      BigDecimal parkingTotal,
      BigDecimal otherTotal
  ) {
    purchaseOrder.setTollChargeAmount(positive(tollTotal) ? tollTotal : ZERO);
    purchaseOrder.setTollQty(positive(tollTotal) ? BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP) : ZERO);
    purchaseOrder.setTollTotal(positive(tollTotal) ? tollTotal : ZERO);
    purchaseOrder.setParkingChargeAmount(positive(parkingTotal) ? parkingTotal : ZERO);
    purchaseOrder.setParkingQty(positive(parkingTotal) ? BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP) : ZERO);
    purchaseOrder.setParkingTotal(positive(parkingTotal) ? parkingTotal : ZERO);
    purchaseOrder.setOtherChargeAmount(positive(otherTotal) ? otherTotal : ZERO);
    purchaseOrder.setOtherQty(positive(otherTotal) ? BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP) : ZERO);
    purchaseOrder.setOtherTotal(positive(otherTotal) ? otherTotal : ZERO);

    BigDecimal nonTaxableTotal = sum(purchaseOrder.getTollTotal(), purchaseOrder.getParkingTotal(), purchaseOrder.getOtherTotal());
    purchaseOrder.setNonTaxableTotal(nonTaxableTotal);
    purchaseOrder.setTotalAmount(sum(purchaseOrder.getTaxableTotalWithGst(), nonTaxableTotal));
    purchaseOrder.setLineItemCount(buildLineItemCount(purchaseOrder));
    purchaseOrder.setLineItemsSnapshot(buildLineItemSnapshot(purchaseOrder));
  }

  private PurchaseOrder buildPurchaseOrder(
      Trip trip,
      TripSummary tripSummary,
      PricingContext pricingContext,
      ChargeSnapshot chargeSnapshot
  ) {
    PurchaseOrder purchaseOrder = new PurchaseOrder();
    purchaseOrder.setTripSummary(tripSummary);
    purchaseOrder.setTenant(trip.getClientVendor() != null ? trip.getClientVendor()
        : trip.getOrganisation() != null ? trip.getOrganisation() : trip.getTenant());
    purchaseOrder.setStatus(PurchaseOrder.PurchaseOrderStatus.GENERATED);

    purchaseOrder.setOrderNumber(buildOrderNumber(pricingContext.supplier()));
    purchaseOrder.setDocumentType("PO");
    purchaseOrder.setCurrencyCode("INR");

    long now = System.currentTimeMillis();
    purchaseOrder.setDocumentDate(now);
    purchaseOrder.setDueDate(now);
    purchaseOrder.setBillingPeriodStart(trip.getStartDate());
    purchaseOrder.setBillingPeriodEnd(trip.getEndDate());

    purchaseOrder.setBillToName(pricingContext.billTo().getTenantName());
    purchaseOrder.setBillToCode(pricingContext.billTo().getTenantUniqueCode());
    purchaseOrder.setBillToGstin(pricingContext.billTo().getGstNumber());
    purchaseOrder.setBillToAddress(pricingContext.billTo().getAddress());

    purchaseOrder.setSupplierName(pricingContext.supplier().getTenantName());
    purchaseOrder.setSupplierVendor(pricingContext.supplier());
    purchaseOrder.setSupplierPhone(pricingContext.supplier().getContactEmail());
    purchaseOrder.setSupplierAddress(pricingContext.supplier().getAddress());

    purchaseOrder.setGarageStartTime(tripSummary.getGarageStartTime());
    purchaseOrder.setGarageEndTime(tripSummary.getGarageEndTime());
    purchaseOrder.setTripStartTime(tripSummary.getTripStartTime());
    purchaseOrder.setTripStartKmOdo(tripSummary.getTripStartKmOdo());
    purchaseOrder.setTripStartKmOdoImage(tripSummary.getTripStartKmOdoImage());
    purchaseOrder.setTripEndTime(tripSummary.getTripEndTime());
    purchaseOrder.setTripEndKmOdo(tripSummary.getTripEndKmOdo());
    purchaseOrder.setTripEndKmOdoImage(tripSummary.getTripEndKmOdoImage());
    LocalBilling.Usage usage = chargeSnapshot.usage();
    purchaseOrder.setTripDuration(usage == null ? tripSummary.getTripDuration() : Long.valueOf(usage.millis()));
    purchaseOrder.setTripDistance(usage == null ? tripSummary.getTripDistance() : Long.valueOf(usage.km()));
    purchaseOrder.setTripExtraKmOdo(usage == null ? tripSummary.getTripExtraKmOdo() : Long.valueOf(usage.extraKm()));
    purchaseOrder.setTripExtraKm(usage == null ? tripSummary.getTripExtraKm() : Long.valueOf(usage.extraKm()));
    purchaseOrder.setTripExtraHr(usage == null ? tripSummary.getTripExtraHr() : Long.valueOf(usage.extraHours().setScale(0, RoundingMode.CEILING).longValue()));
    purchaseOrder.setTripStartGPSKM(tripSummary.getTripStartGPSKM());
    purchaseOrder.setTripEndGPSKM(tripSummary.getTripEndGPSKM());
    purchaseOrder.setTripGPSDuration(tripSummary.getTripGPSDuration());
    purchaseOrder.setTripGPSDistance(tripSummary.getTripGPSDistance());
    purchaseOrder.setDispatchLat(tripSummary.getDispatchLat());
    purchaseOrder.setDispatchLng(tripSummary.getDispatchLng());
    purchaseOrder.setArrivedLat(tripSummary.getArrivedLat());
    purchaseOrder.setArrivedLng(tripSummary.getArrivedLng());
    purchaseOrder.setTripStartLat(tripSummary.getTripStartLat());
    purchaseOrder.setTripStartLng(tripSummary.getTripStartLng());
    purchaseOrder.setTripEndLat(tripSummary.getTripEndLat());
    purchaseOrder.setTripEndLng(tripSummary.getTripEndLng());
    purchaseOrder.setGarageEndLat(tripSummary.getGarageEndLat());
    purchaseOrder.setGarageEndLng(tripSummary.getGarageEndLng());

    purchaseOrder.setTripCalculationFieldName(pricingContext.dutyTypeName());
    purchaseOrder.setExtraHrCalculationFieldName("tripExtraHr");
    purchaseOrder.setExtraKmCalculationFieldName("tripExtraKm");
    purchaseOrder.setRateCardPackageName(pricingContext.rateCardPackageName());

    purchaseOrder.setBaseFareAmount(chargeSnapshot.baseFareAmount());
    purchaseOrder.setBaseFareQty(chargeSnapshot.baseFareQty());
    purchaseOrder.setBaseFareTotal(chargeSnapshot.baseFareTotal());

    purchaseOrder.setExtraKmChargeAmount(chargeSnapshot.extraKmAmount());
    purchaseOrder.setExtraKmQty(chargeSnapshot.extraKmQty());
    purchaseOrder.setExtraKmTotal(chargeSnapshot.extraKmTotal());

    purchaseOrder.setExtraHrChargeAmount(chargeSnapshot.extraHrAmount());
    purchaseOrder.setExtraHrQty(chargeSnapshot.extraHrQty());
    purchaseOrder.setExtraHrTotal(chargeSnapshot.extraHrTotal());

    purchaseOrder.setDailyAllowanceChargeAmount(chargeSnapshot.dailyAllowanceAmount());
    purchaseOrder.setDailyAllowanceQty(chargeSnapshot.dailyAllowanceQty());
    purchaseOrder.setDailyAllowanceTotal(chargeSnapshot.dailyAllowanceTotal());
    purchaseOrder.setEarlyAllowanceChargeAmount(chargeSnapshot.earlyAllowanceAmount());
    purchaseOrder.setEarlyAllowanceQty(chargeSnapshot.earlyAllowanceQty());
    purchaseOrder.setEarlyAllowanceTotal(chargeSnapshot.earlyAllowanceTotal());
    purchaseOrder.setLateAllowanceChargeAmount(chargeSnapshot.lateAllowanceAmount());
    purchaseOrder.setLateAllowanceQty(chargeSnapshot.lateAllowanceQty());
    purchaseOrder.setLateAllowanceTotal(chargeSnapshot.lateAllowanceTotal());
    purchaseOrder.setHourlyAllowanceCharge(chargeSnapshot.hourlyAllowanceCharge());
    purchaseOrder.setHourlyAllowanceQty(chargeSnapshot.hourlyAllowanceQty());
    purchaseOrder.setHourlyAllowanceAmount(chargeSnapshot.hourlyAllowanceAmount());

    purchaseOrder.setTollChargeAmount(chargeSnapshot.tollAmount());
    purchaseOrder.setTollQty(chargeSnapshot.tollQty());
    purchaseOrder.setTollTotal(chargeSnapshot.tollTotal());

    purchaseOrder.setParkingChargeAmount(chargeSnapshot.parkingAmount());
    purchaseOrder.setParkingQty(chargeSnapshot.parkingQty());
    purchaseOrder.setParkingTotal(chargeSnapshot.parkingTotal());

    purchaseOrder.setOtherChargeAmount(chargeSnapshot.otherAmount());
    purchaseOrder.setOtherQty(chargeSnapshot.otherQty());
    purchaseOrder.setOtherTotal(chargeSnapshot.otherTotal());

    BigDecimal taxableSubTotal = sum(
        purchaseOrder.getBaseFareTotal(),
        purchaseOrder.getExtraKmTotal(),
        purchaseOrder.getExtraHrTotal(),
        purchaseOrder.getDailyAllowanceTotal(),
        purchaseOrder.getEarlyAllowanceTotal(),
        purchaseOrder.getLateAllowanceTotal(),
        purchaseOrder.getHourlyAllowanceAmount()
    );
    BigDecimal nonTaxableTotal = sum(
        purchaseOrder.getTollTotal(),
        purchaseOrder.getParkingTotal(),
        purchaseOrder.getOtherTotal()
    );

    purchaseOrder.setTaxableSubTotal(taxableSubTotal);
    applyTaxes(purchaseOrder, pricingContext.taxRates(), taxableSubTotal);
    purchaseOrder.setTaxableTotalWithGst(sum(taxableSubTotal, purchaseOrder.getGstAmount()));
    purchaseOrder.setNonTaxableTotal(nonTaxableTotal);
    purchaseOrder.setRoundOffAmount(ZERO);
    purchaseOrder.setTotalAmount(sum(purchaseOrder.getTaxableTotalWithGst(), nonTaxableTotal));

    purchaseOrder.setLineItemCount(buildLineItemCount(purchaseOrder));
    purchaseOrder.setLineItemsSnapshot(buildLineItemSnapshot(purchaseOrder));
    purchaseOrder.setNotes(pricingContext.notes());

    return purchaseOrder;
  }

  private void applyTaxes(PurchaseOrder purchaseOrder, TaxRateSummary taxRateSummary, BigDecimal taxableSubTotal) {
    BigDecimal cgstPercentage = scaleCurrency(taxRateSummary.cgstPercentage());
    BigDecimal sgstPercentage = scaleCurrency(taxRateSummary.sgstPercentage());
    BigDecimal igstPercentage = scaleCurrency(taxRateSummary.igstPercentage());

    BigDecimal cgstAmount = calculateTaxAmount(taxableSubTotal, cgstPercentage);
    BigDecimal sgstAmount = calculateTaxAmount(taxableSubTotal, sgstPercentage);
    BigDecimal igstAmount = calculateTaxAmount(taxableSubTotal, igstPercentage);

    purchaseOrder.setCgstPercentage(cgstPercentage);
    purchaseOrder.setCgstAmount(cgstAmount);
    purchaseOrder.setSgstPercentage(sgstPercentage);
    purchaseOrder.setSgstAmount(sgstAmount);
    purchaseOrder.setIgstPercentage(igstPercentage);
    purchaseOrder.setIgstAmount(igstAmount);

    BigDecimal gstPercentage = sum(cgstPercentage, sgstPercentage, igstPercentage);
    BigDecimal gstAmount = sum(cgstAmount, sgstAmount, igstAmount);

    purchaseOrder.setGstPercentage(gstPercentage);
    purchaseOrder.setGstAmount(gstAmount);
  }

  private BigDecimal calculateTaxAmount(BigDecimal taxableSubTotal, BigDecimal percentage) {
    if (taxableSubTotal == null || percentage == null || percentage.signum() == 0) {
      return ZERO;
    }
    return scaleCurrency(taxableSubTotal.multiply(percentage).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP));
  }

  private Integer buildLineItemCount(PurchaseOrder purchaseOrder) {
    int count = 0;
    if (positive(purchaseOrder.getBaseFareTotal())) {
      count++;
    }
    if (positive(purchaseOrder.getExtraKmTotal())) {
      count++;
    }
    if (positive(purchaseOrder.getExtraHrTotal())) {
      count++;
    }
    if (positive(purchaseOrder.getDailyAllowanceTotal())) count++;
    if (positive(purchaseOrder.getEarlyAllowanceTotal())) count++;
    if (positive(purchaseOrder.getLateAllowanceTotal())) count++;
    if (positive(purchaseOrder.getHourlyAllowanceAmount())) count++;
    if (positive(purchaseOrder.getTollTotal())) {
      count++;
    }
    if (positive(purchaseOrder.getParkingTotal())) {
      count++;
    }
    if (positive(purchaseOrder.getOtherTotal())) {
      count++;
    }
    return count;
  }

  private String buildLineItemSnapshot(PurchaseOrder purchaseOrder) {
    StringBuilder builder = new StringBuilder();
    builder.append("[");
    appendLineItem(builder, "baseFare", purchaseOrder.getBaseFareQty(), purchaseOrder.getBaseFareAmount(), purchaseOrder.getBaseFareTotal());
    appendLineItem(builder, "extraKm", purchaseOrder.getExtraKmQty(), purchaseOrder.getExtraKmChargeAmount(), purchaseOrder.getExtraKmTotal());
    appendLineItem(builder, "extraHr", purchaseOrder.getExtraHrQty(), purchaseOrder.getExtraHrChargeAmount(), purchaseOrder.getExtraHrTotal());
    appendLineItem(builder, "dailyAllowance", purchaseOrder.getDailyAllowanceQty(), purchaseOrder.getDailyAllowanceChargeAmount(), purchaseOrder.getDailyAllowanceTotal());
    appendLineItem(builder, "earlyAllowance", purchaseOrder.getEarlyAllowanceQty(), purchaseOrder.getEarlyAllowanceChargeAmount(), purchaseOrder.getEarlyAllowanceTotal());
    appendLineItem(builder, "lateAllowance", purchaseOrder.getLateAllowanceQty(), purchaseOrder.getLateAllowanceChargeAmount(), purchaseOrder.getLateAllowanceTotal());
    appendLineItem(builder, "hourlyAllowance", purchaseOrder.getHourlyAllowanceQty(), purchaseOrder.getHourlyAllowanceCharge(), purchaseOrder.getHourlyAllowanceAmount());
    appendLineItem(builder, "toll", purchaseOrder.getTollQty(), purchaseOrder.getTollChargeAmount(), purchaseOrder.getTollTotal());
    appendLineItem(builder, "parking", purchaseOrder.getParkingQty(), purchaseOrder.getParkingChargeAmount(), purchaseOrder.getParkingTotal());
    appendLineItem(builder, "other", purchaseOrder.getOtherQty(), purchaseOrder.getOtherChargeAmount(), purchaseOrder.getOtherTotal());
    if (builder.length() > 1 && builder.charAt(builder.length() - 1) == ',') {
      builder.deleteCharAt(builder.length() - 1);
    }
    builder.append("]");
    return "{\"items\":" + builder + "}";
  }

  private void appendLineItem(StringBuilder builder, String label, BigDecimal qty, BigDecimal amount, BigDecimal total) {
    if (!positive(total)) {
      return;
    }
    builder.append("{\"label\":\"")
        .append(label)
        .append("\",\"qty\":\"")
        .append(scaleCurrency(qty).toPlainString())
        .append("\",\"amount\":\"")
        .append(scaleCurrency(amount).toPlainString())
        .append("\",\"total\":\"")
        .append(scaleCurrency(total).toPlainString())
        .append("\"},");
  }

  private String buildOrderNumber(Tenant vendor) {
    if (vendor == null || vendor.getId() == null) {
      throw new RuntimeException("PO number cannot be generated because the supplier vendor is missing");
    }
    // Locking the vendor row also serializes the first PO for a vendor, when no
    // rule row exists yet and therefore cannot itself be locked.
    Tenant lockedVendor = tenantRepository.findByIdForUpdate(vendor.getId())
        .orElseThrow(() -> new RuntimeException("Supplier vendor not found for PO number generation"));
    PurchaseOrderNumberRule rule = purchaseOrderNumberRuleRepository
        .findWithLockByVendor_IdAndIsDefaultTrueAndIsDeletedFalse(lockedVendor.getId())
        .orElseGet(() -> createDefaultPurchaseOrderNumberRule(lockedVendor));

    long sequence = rule.getNextSequence();
    String orderNumber = rule.formatPurchaseOrderNumber(sequence);
    rule.setNextSequence(sequence + 1);
    purchaseOrderNumberRuleRepository.save(rule);
    return orderNumber;
  }

  private PurchaseOrderNumberRule createDefaultPurchaseOrderNumberRule(Tenant vendor) {
    PurchaseOrderNumberRule rule = new PurchaseOrderNumberRule();
    rule.setVendor(vendor);
    rule.setPeriod(currentFinancialYear());
    rule.setSequenceStart(1L);
    rule.setNextSequence(1L);
    rule.setNextCombinedSequence(1L);
    rule.setIsDefault(true);
    return purchaseOrderNumberRuleRepository.saveAndFlush(rule);
  }

  private String currentFinancialYear() {
    LocalDate today = LocalDate.now(BUSINESS_TIME_ZONE);
    int startYear = today.getMonthValue() >= 4 ? today.getYear() : today.getYear() - 1;
    return startYear + "_" + (startYear + 1);
  }

  private PricingContext resolvePricingContext(Trip trip) {
    if (trip.getVendor() == null) {
      throw new RuntimeException("Trip vendor is required for billing");
    }
    if (trip.getClientVendor() != null) {
      return resolveAssociateCustomerPricingContext(trip, resolveOriginalBookingVendor(trip));
    }
    if (trip.getAssignedByVendor() != null
        && trip.getAssignedByVendor().getId() != null
        && !Objects.equals(trip.getAssignedByVendor().getId(), trip.getVendor().getId())) {
      return resolvePartnerPricingContext(trip);
    }
    return resolveOrganisationPricingContext(trip);
  }

  private PricingContext resolveOrganisationPricingContext(Trip trip) {
    return resolveOrganisationPricingContext(trip, trip.getVendor());
  }

  private PricingContext resolveOrganisationPricingContext(Trip trip, Tenant billingVendor) {
    if (billingVendor == null || billingVendor.getId() == null) {
      throw new RuntimeException("Trip vendor is required for billing");
    }
    if (trip.getOrganisation() == null || trip.getOrganisation().getId() == null) {
      throw new RuntimeException("Trip organisation is required for vendor to organisation billing");
    }

    VendorOrganisation vendorOrganisation = vendorOrganisationRepository
        .findByVendorAndOrganisation_Id(billingVendor, trip.getOrganisation().getId())
        .orElseThrow(() -> new RuntimeException("Vendor organisation relationship not found for trip"));

    if (vendorOrganisation.getContractStatus() != VendorOrganisation.ContractStatus.ACTIVE) {
      throw new RuntimeException("Vendor organisation contract is not active for trip billing");
    }

    List<UUID> packageRateIds = defaultPackageRateIds(null, vendorOrganisation, trip);
    VendorOrganisationRateCard rateCard = vendorOrganisationRateCardRepository
        .findByVendorOrganisationIdAndIsDeletedFalse(vendorOrganisation.getId())
        .stream()
        .filter(card -> card.getApprovalStatus() == VendorOrganisationRateCard.ApprovalStatus.APPROVED)
        .filter(card -> packageRateIds == null || packageRateIds.contains(card.getId()))
        .filter(card -> matchesRateCard(card.getVehicleType(), card.getDutyType(), card.getCity(), trip))
        .max(Comparator.comparing(card -> card.getApprovedAt() == null ? 0L : card.getApprovedAt()))
        .orElseThrow(() -> new RuntimeException("No approved vendor organisation rate card found for trip"));

    // Taxes are contract-specific. Do not apply every tax configured for the
    // vendor; apply only the taxes selected on this vendor-organisation link.
    List<Tax> taxes = vendorOrganisation.getTaxList();

    return new PricingContext(
        trip.getOrganisation(),
        billingVendor,
        rateCard.getBaseFare(),
        rateCard.getExtraKmCharges(),
        rateCard.getExtraHrCharges(),
        rateCard.getDailyAllowanceCharges(),
        rateCard.getEarlyAllowanceCharges(),
        rateCard.getLateAllowanceCharges(),
        rateCard.getHourlyAllowance(),
        Boolean.TRUE.equals(rateCard.getIsHourlyAllowance()),
        rateCard.getEarlyAllowanceEndTime(),
        rateCard.getLateAllowanceStartTime(),
        rateCard.getAllowanceCutOffHrs(),
        rateCard.getNoOfDaysHourCutoff(),
        rateCard.getDutyType() == null ? null : rateCard.getDutyType().getTypeOfDuty(),
        buildTaxRateSummaryForTaxes(taxes),
        trip.getDutyType() == null ? null : trip.getDutyType().getName(),
        buildRateCardPackageName(rateCard.getCity(), trip.getVehicleType(), trip.getDutyType()),
        "Vendor to organisation billing",
        rateCard.getId(),
        "VENDOR_ORGANISATION",
        LocalBilling.from(vendorOrganisation, rateCard.getDutyType()));
  }

  private PricingContext resolveAssociateCustomerPricingContext(Trip trip, Tenant supplierVendor) {
    if (trip.getClientVendor() == null || supplierVendor == null) {
      throw new RuntimeException("Associate customer and supplier vendor are required for billing");
    }
    VendorPartner relationship = vendorPartnerRepository
        .findByPrimaryVendorAndPartnerVendor(supplierVendor, trip.getClientVendor())
        .filter(link -> !Boolean.TRUE.equals(link.getIsDeleted()))
        .filter(link -> !Boolean.FALSE.equals(link.getIsActive()))
        .filter(link -> Boolean.TRUE.equals(link.getIsAssociateCustomer()))
        .orElseThrow(() -> new RuntimeException("Associate customer relationship not found for trip"));
    if (relationship.getContractStatus() != VendorPartner.ContractStatus.ACTIVE) {
      throw new RuntimeException("Associate customer contract is not active for trip billing");
    }
    List<UUID> packageRateIds = defaultPackageRateIds(relationship, null, trip);
    VendorPartnerRateCard rateCard = vendorPartnerRateCardRepository
        .findByVendorPartnerIdAndIsDeletedFalse(relationship.getId())
        .stream()
        .filter(card -> card.getApprovalStatus() == VendorPartnerRateCard.ApprovalStatus.APPROVED)
        .filter(card -> packageRateIds == null || packageRateIds.contains(card.getId()))
        .filter(card -> matchesRateCard(card.getVehicleType(), card.getDutyType(), card.getCity(), trip))
        .findFirst()
        .orElseThrow(() -> new RuntimeException("No approved associate customer rate card found for trip"));

    return new PricingContext(
        trip.getClientVendor(), supplierVendor,
        rateCard.getBaseFare(), rateCard.getExtraKmCharges(), rateCard.getExtraHrCharges(),
        rateCard.getDailyAllowanceCharges(), rateCard.getEarlyAllowanceCharges(), rateCard.getLateAllowanceCharges(),
        rateCard.getHourlyAllowance(), Boolean.TRUE.equals(rateCard.getIsHourlyAllowance()),
        rateCard.getEarlyAllowanceEndTime(), rateCard.getLateAllowanceStartTime(),
        rateCard.getAllowanceCutOffHrs(), rateCard.getNoOfDaysHourCutoff(),
        rateCard.getDutyType() == null ? null : rateCard.getDutyType().getTypeOfDuty(),
        buildTaxRateSummaryForTaxes(relationship.getTaxList()),
        trip.getDutyType() == null ? null : trip.getDutyType().getName(),
        buildRateCardPackageName(rateCard.getCity(), trip.getVehicleType(), trip.getDutyType()),
        "Vendor to associate customer billing",
        rateCard.getId(),
        "VENDOR_PARTNER",
        LocalBilling.from(relationship, rateCard.getDutyType()));
  }

  private PricingContext resolvePartnerPricingContext(Trip trip) {
    return resolvePartnerPricingContext(trip, trip.getAssignedByVendor(), trip.getVendor());
  }

  private PricingContext resolvePartnerPricingContext(Trip trip, Tenant payerVendor, Tenant payeeVendor) {
    if (payerVendor == null || payerVendor.getId() == null || payeeVendor == null || payeeVendor.getId() == null) {
      throw new RuntimeException("Both vendors are required for partner billing");
    }
    VendorPartner vendorPartner = vendorPartnerRepository
        .findByPrimaryVendorAndPartnerVendor(payerVendor, payeeVendor)
        .orElseThrow(() -> new RuntimeException("Vendor partner relationship not found for trip"));

    if (vendorPartner.getContractStatus() != VendorPartner.ContractStatus.ACTIVE) {
      throw new RuntimeException("Vendor partner contract is not active for trip billing");
    }

    List<UUID> packageRateIds = defaultPackageRateIds(vendorPartner, null, trip);
    VendorPartnerRateCard rateCard = vendorPartnerRateCardRepository
        .findByVendorPartnerIdAndIsDeletedFalse(vendorPartner.getId())
        .stream()
        .filter(card -> card.getApprovalStatus() == VendorPartnerRateCard.ApprovalStatus.APPROVED)
        .filter(card -> packageRateIds == null || packageRateIds.contains(card.getId()))
        .filter(card -> matchesRateCard(card.getVehicleType(), card.getDutyType(), card.getCity(), trip))
        .findFirst()
        .orElseThrow(() -> new RuntimeException("No approved vendor partner rate card found for trip"));

    // Taxes are contract-specific. The Vendor A -> Vendor B payable must use
    // only the CGST/SGST/IGST taxes selected on this partner relationship.
    List<Tax> taxes = vendorPartner.getTaxList();

    return new PricingContext(
        vendorPartner.getPrimaryVendor(),
        vendorPartner.getPartnerVendor(),
        rateCard.getBaseFare(),
        rateCard.getExtraKmCharges(),
        rateCard.getExtraHrCharges(),
        ZERO, ZERO, ZERO, ZERO, false, null, null, null, null, null,
        buildTaxRateSummaryForTaxes(taxes),
        trip.getDutyType() == null ? null : trip.getDutyType().getName(),
        buildRateCardPackageName(rateCard.getCity(), trip.getVehicleType(), trip.getDutyType()),
        "Partner vendor to primary vendor billing",
        rateCard.getId(),
        "VENDOR_PARTNER",
        LocalBilling.from(vendorPartner, rateCard.getDutyType()));
  }

  private List<UUID> defaultPackageRateIds(VendorPartner partner, VendorOrganisation organisation, Trip trip) {
    RateCardPackage selected = partner != null
        ? rateCardPackageRepository.findByVendorPartner_IdAndIsDefaultTrueAndIsDeletedFalse(partner.getId()).orElse(null)
        : rateCardPackageRepository.findByVendorOrganisation_IdAndIsDefaultTrueAndIsDeletedFalse(organisation.getId()).orElse(null);
    if (selected == null) return null; // legacy contracts keep using their existing approved-rate selection
    // Trip startDate is stored as epoch seconds, while package validity is epoch milliseconds.
    long tripTime = trip.getStartDate() == null
        ? Instant.now().toEpochMilli()
        : trip.getStartDate() < 100_000_000_000L ? trip.getStartDate() * 1_000L : trip.getStartDate();
    if ((selected.getValidFrom() != null && tripTime < selected.getValidFrom())
        || (selected.getValidTo() != null && tripTime > selected.getValidTo())) {
      throw new RuntimeException("Default rate card package is not valid for the trip date");
    }
    return selected.getItems().stream().map(item -> item.getVendorPartnerRateCard() != null
        ? item.getVendorPartnerRateCard().getId() : item.getVendorOrganisationRateCard().getId()).toList();
  }

  private boolean matchesRateCard(com.example.trip_sheet_backend.models.VehicleType rateCardVehicleType,
      DutyType rateCardDutyType, String rateCardCity, Trip trip) {
    if (trip.getVehicleType() == null || trip.getDutyType() == null) {
      return false;
    }
    return rateCardVehicleType != null
        && rateCardDutyType != null
        && trip.getCity() != null && !trip.getCity().isBlank()
        && rateCardCity != null && rateCardCity.trim().equalsIgnoreCase(trip.getCity().trim())
        && Objects.equals(rateCardVehicleType.getId(), trip.getVehicleType().getId())
        && Objects.equals(rateCardDutyType.getId(), trip.getDutyType().getId());
  }

  private String buildRateCardPackageName(String city, com.example.trip_sheet_backend.models.VehicleType vehicleType, DutyType dutyType) {
    String vehicleName = vehicleType == null ? "vehicle" : vehicleType.getDefaultName();
    String dutyTypeName = dutyType == null ? "duty" : dutyType.getName();
    String cityPart = city == null || city.isBlank() ? "default-city" : city.trim();
    return cityPart + " | " + vehicleName + " | " + dutyTypeName;
  }

  private TaxRateSummary buildTaxRateSummaryForTaxes(List<Tax> taxes) {
    TaxRateSummary summary = new TaxRateSummary(ZERO, ZERO, ZERO);
    if (taxes == null) {
      return summary;
    }
    for (Tax tax : taxes) {
      if (tax == null || Boolean.FALSE.equals(tax.getIsActive())) {
        continue;
      }
      summary = addTax(summary, tax);
    }
    return summary;
  }

  private TaxRateSummary addTax(TaxRateSummary current, Tax tax) {
    if (tax == null || tax.getTaxType() == null || tax.getTaxPercentage() == null) {
      return current;
    }

    return switch (tax.getTaxType()) {
      case CGST -> new TaxRateSummary(sum(current.cgstPercentage(), tax.getTaxPercentage()), current.sgstPercentage(), current.igstPercentage());
      case SGST -> new TaxRateSummary(current.cgstPercentage(), sum(current.sgstPercentage(), tax.getTaxPercentage()), current.igstPercentage());
      case IGST -> new TaxRateSummary(current.cgstPercentage(), current.sgstPercentage(), sum(current.igstPercentage(), tax.getTaxPercentage()));
    };
  }

  private ChargeSnapshot buildChargeSnapshot(TripSummary tripSummary, PricingContext pricingContext) {
    BigDecimal baseFareAmount = scaleCurrency(pricingContext.baseFare());
    BigDecimal baseFareQty = pricingContext.dutyType() == DutyType.typeDuty.OUTSTATION
        ? scaleNumber(calculateOutstationDays(tripSummary))
        : BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
    BigDecimal baseFareTotal = scaleCurrency(baseFareAmount.multiply(baseFareQty));

    Trip trip = tripSummary.getTripId();
    LocalBilling rules = pricingContext.localBilling();
    LocalBilling.Usage usage = rules != null && rules.structure() != null && !rules.structure().isBlank()
        && trip.getDutyType().getTypeOfDuty() == DutyType.typeDuty.LOCAL
        ? rules.calculate(tripSummary, trip.getDispatchCenter(), dispatchRadiusKm) : null;
    BigDecimal extraKmQty = usage == null ? scaleNumber(tripSummary.getTripExtraKm()) : scaleNumber(usage.extraKm());
    BigDecimal extraKmAmount = scaleCurrency(pricingContext.extraKmCharge());
    BigDecimal extraKmTotal = scaleCurrency(extraKmAmount.multiply(extraKmQty));

    BigDecimal extraHrQty = usage == null ? scaleNumber(tripSummary.getTripExtraHr()) : usage.extraHours();
    BigDecimal extraHrAmount = scaleCurrency(pricingContext.extraHrCharge());
    BigDecimal extraHrTotal = scaleCurrency(extraHrAmount.multiply(extraHrQty));

    AllowanceSnapshot allowances = calculateAllowances(tripSummary, pricingContext);

    BigDecimal tollTotal = ZERO;
    BigDecimal parkingTotal = ZERO;
    BigDecimal otherTotal = ZERO;
    for (TripCharges charge : tripSummary.getTripCharges()) {
      if (charge == null || charge.getAmount() == null || charge.getType() == null) {
        continue;
      }
      BigDecimal amount = scaleCurrency(BigDecimal.valueOf(charge.getAmount()));
      switch (charge.getType()) {
        case Toll -> tollTotal = tollTotal.add(amount);
        case Parking -> parkingTotal = parkingTotal.add(amount);
        case Other -> otherTotal = otherTotal.add(amount);
      }
    }

    BigDecimal totalAmount = sum(baseFareTotal, extraKmTotal, extraHrTotal,
        allowances.dailyTotal(), allowances.earlyTotal(), allowances.lateTotal(), allowances.hourlyTotal(),
        tollTotal, parkingTotal, otherTotal);

    return new ChargeSnapshot(
        usage,
        baseFareAmount,
        baseFareQty,
        baseFareTotal,
        extraKmAmount,
        extraKmQty,
        extraKmTotal,
        extraHrAmount,
        extraHrQty,
        extraHrTotal,
        allowances.dailyAmount(),
        allowances.dailyQty(),
        allowances.dailyTotal(),
        allowances.earlyAmount(),
        allowances.earlyQty(),
        allowances.earlyTotal(),
        allowances.lateAmount(),
        allowances.lateQty(),
        allowances.lateTotal(),
        allowances.hourlyAmount(),
        allowances.hourlyQty(),
        allowances.hourlyTotal(),
        positive(tollTotal) ? tollTotal : ZERO,
        positive(tollTotal) ? BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP) : ZERO,
        positive(parkingTotal) ? parkingTotal : ZERO,
        positive(parkingTotal) ? BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP) : ZERO,
        positive(otherTotal) ? otherTotal : ZERO,
        positive(otherTotal) ? BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP) : ZERO,
        totalAmount
    );
  }

  private AllowanceSnapshot calculateAllowances(TripSummary tripSummary, PricingContext context) {
    long startMillis = firstPositive(tripSummary.getTripStartTime(), tripSummary.getGarageStartTime(), tripSummary.getTripId().getStartDate());
    long endMillis = firstPositive(tripSummary.getTripEndTime(), tripSummary.getGarageEndTime(), tripSummary.getTripId().getEndDate());
    if (startMillis <= 0 || endMillis < startMillis) {
      return AllowanceSnapshot.zero();
    }

    // Rate-card allowance times are business-local times. Railway runs in UTC, so
    // using the host default zone causes late-night windows to be evaluated on the
    // wrong day.
    LocalDateTime start = LocalDateTime.ofInstant(Instant.ofEpochMilli(startMillis), BUSINESS_TIME_ZONE);
    LocalDateTime end = LocalDateTime.ofInstant(Instant.ofEpochMilli(endMillis), BUSINESS_TIME_ZONE);
    BigDecimal dailyQty = dailyAllowanceQuantity(start, end, context);
    BigDecimal dailyAmount = scaleCurrency(context.dailyAllowanceCharge());

    BigDecimal earlyAmount = scaleCurrency(context.earlyAllowanceCharge());
    BigDecimal earlyQty = positive(earlyAmount)
        && startsBeforeAllowanceEndTime(start, context.earlyAllowanceEndTime()) ? BigDecimal.ONE : ZERO;

    LateWindowOverlap lateOverlap = calculateLateWindowOverlap(
        start,
        end,
        context.lateAllowanceStartTime(),
        context.allowanceCutOffHrs(),
        context.earlyAllowanceEndTime());
    BigDecimal lateAmount = scaleCurrency(context.lateAllowanceCharge());
    BigDecimal hourlyAmount = scaleCurrency(context.hourlyAllowanceCharge());
    BigDecimal lateQty = !context.isHourlyAllowance() && positive(lateAmount) && lateOverlap.windowCount() > 0
        ? BigDecimal.valueOf(lateOverlap.windowCount()) : ZERO;
    BigDecimal hourlyQty = context.isHourlyAllowance() && positive(hourlyAmount) && lateOverlap.minutes() > 0
        ? BigDecimal.valueOf((lateOverlap.minutes() + 59) / 60) : ZERO;

    return new AllowanceSnapshot(
        dailyAmount, scaleCurrency(dailyQty), scaleCurrency(dailyAmount.multiply(dailyQty)),
        earlyAmount, scaleCurrency(earlyQty), scaleCurrency(earlyAmount.multiply(earlyQty)),
        lateAmount, scaleCurrency(lateQty), scaleCurrency(lateAmount.multiply(lateQty)),
        hourlyAmount, scaleCurrency(hourlyQty), scaleCurrency(hourlyAmount.multiply(hourlyQty))
    );
  }

  private BigDecimal dailyAllowanceQuantity(LocalDateTime start, LocalDateTime end, PricingContext context) {
    if (context.dutyType() != DutyType.typeDuty.OUTSTATION) return ZERO;
    return BigDecimal.valueOf(ChronoUnit.DAYS.between(start.toLocalDate(), end.toLocalDate()) + 1L);
  }

  private long calculateOutstationDays(TripSummary tripSummary) {
    Long startMillis = tripSummary.getTripStartTime();
    Long endMillis = tripSummary.getTripEndTime();
    if (startMillis == null || endMillis == null || endMillis < startMillis) {
      return 1L;
    }
    LocalDate startDate = Instant.ofEpochMilli(startMillis).atZone(BUSINESS_TIME_ZONE).toLocalDate();
    LocalDate endDate = Instant.ofEpochMilli(endMillis).atZone(BUSINESS_TIME_ZONE).toLocalDate();
    return ChronoUnit.DAYS.between(startDate, endDate) + 1L;
  }

  private boolean startsBeforeAllowanceEndTime(LocalDateTime start, LocalTime allowanceEndTime) {
    return allowanceEndTime != null && start.toLocalTime().isBefore(allowanceEndTime);
  }

  private LateWindowOverlap calculateLateWindowOverlap(
      LocalDateTime start,
      LocalDateTime end,
      LocalTime lateStartTime,
      Integer allowanceCutOffHrs,
      LocalTime earlyStartTime
  ) {
    if (lateStartTime == null || !end.isAfter(start)) {
      return LateWindowOverlap.zero();
    }

    long overlapMinutes = 0;
    long overlappingWindows = 0;
    for (LocalDateTime cursor = start.toLocalDate().atTime(lateStartTime).minusDays(1);
         !cursor.isAfter(end); cursor = cursor.plusDays(1)) {
      LocalDateTime windowEnd;
      if (allowanceCutOffHrs != null && allowanceCutOffHrs > 0) {
        windowEnd = cursor.plusHours(allowanceCutOffHrs.longValue());
      } else if (earlyStartTime != null) {
        // Backward-compatible fallback for existing rate cards that do not yet
        // provide an explicit allowance cutoff.
        windowEnd = cursor.toLocalDate().atTime(earlyStartTime);
        if (!windowEnd.isAfter(cursor)) {
          windowEnd = windowEnd.plusDays(1);
        }
      } else {
        continue;
      }
      LocalDateTime overlapStart = cursor.isAfter(start) ? cursor : start;
      LocalDateTime overlapEnd = windowEnd.isBefore(end) ? windowEnd : end;
      if (overlapEnd.isAfter(overlapStart)) {
        overlapMinutes += Duration.between(overlapStart, overlapEnd).toMinutes();
        overlappingWindows++;
      }
    }
    return new LateWindowOverlap(overlapMinutes, overlappingWindows);
  }

  private long firstPositive(Long... values) {
    for (Long value : values) if (value != null && value > 0) return value;
    return 0;
  }

  private BigDecimal scaleCurrency(BigDecimal value) {
    if (value == null) {
      return ZERO;
    }
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  private BigDecimal scaleNumber(Long value) {
    if (value == null || value < 0) {
      return ZERO;
    }
    return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
  }

  private BigDecimal sum(BigDecimal... values) {
    BigDecimal total = ZERO;
    if (values == null) {
      return total;
    }
    for (BigDecimal value : values) {
      if (value != null) {
        total = total.add(value);
      }
    }
    return scaleCurrency(total);
  }

  private boolean positive(BigDecimal value) {
    return value != null && value.compareTo(BigDecimal.ZERO) > 0;
  }

  private record PricingContext(
      Tenant billTo,
      Tenant supplier,
      BigDecimal baseFare,
      BigDecimal extraKmCharge,
      BigDecimal extraHrCharge,
      BigDecimal dailyAllowanceCharge,
      BigDecimal earlyAllowanceCharge,
      BigDecimal lateAllowanceCharge,
      BigDecimal hourlyAllowanceCharge,
      boolean isHourlyAllowance,
      LocalTime earlyAllowanceEndTime,
      LocalTime lateAllowanceStartTime,
      Integer allowanceCutOffHrs,
      Integer noOfDaysHourCutoff,
      DutyType.typeDuty dutyType,
      TaxRateSummary taxRates,
      String dutyTypeName,
      String rateCardPackageName,
      String notes,
      UUID rateCardId,
      String rateCardType,
      LocalBilling localBilling
  ) {
  }

  private record TaxRateSummary(
      BigDecimal cgstPercentage,
      BigDecimal sgstPercentage,
      BigDecimal igstPercentage
  ) {
  }

  private record ChargeSnapshot(
      LocalBilling.Usage usage,
      BigDecimal baseFareAmount,
      BigDecimal baseFareQty,
      BigDecimal baseFareTotal,
      BigDecimal extraKmAmount,
      BigDecimal extraKmQty,
      BigDecimal extraKmTotal,
      BigDecimal extraHrAmount,
      BigDecimal extraHrQty,
      BigDecimal extraHrTotal,
      BigDecimal dailyAllowanceAmount,
      BigDecimal dailyAllowanceQty,
      BigDecimal dailyAllowanceTotal,
      BigDecimal earlyAllowanceAmount,
      BigDecimal earlyAllowanceQty,
      BigDecimal earlyAllowanceTotal,
      BigDecimal lateAllowanceAmount,
      BigDecimal lateAllowanceQty,
      BigDecimal lateAllowanceTotal,
      BigDecimal hourlyAllowanceCharge,
      BigDecimal hourlyAllowanceQty,
      BigDecimal hourlyAllowanceAmount,
      BigDecimal tollAmount,
      BigDecimal tollQty,
      BigDecimal parkingAmount,
      BigDecimal parkingQty,
      BigDecimal otherAmount,
      BigDecimal otherQty,
      BigDecimal totalAmount
  ) {
    private BigDecimal tollTotal() {
      return tollAmount;
    }

    private BigDecimal parkingTotal() {
      return parkingAmount;
    }

    private BigDecimal otherTotal() {
      return otherAmount;
    }
  }

  private record AllowanceSnapshot(
      BigDecimal dailyAmount, BigDecimal dailyQty, BigDecimal dailyTotal,
      BigDecimal earlyAmount, BigDecimal earlyQty, BigDecimal earlyTotal,
      BigDecimal lateAmount, BigDecimal lateQty, BigDecimal lateTotal,
      BigDecimal hourlyAmount, BigDecimal hourlyQty, BigDecimal hourlyTotal
  ) {
    private static AllowanceSnapshot zero() {
      return new AllowanceSnapshot(ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO, ZERO);
    }
  }

  private record LateWindowOverlap(long minutes, long windowCount) {
    private static LateWindowOverlap zero() {
      return new LateWindowOverlap(0L, 0L);
    }
  }
}
