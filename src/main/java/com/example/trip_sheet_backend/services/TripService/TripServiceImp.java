package com.example.trip_sheet_backend.services.TripService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import com.example.trip_sheet_backend.common.services.BaseServiceImp;
import com.example.trip_sheet_backend.common.services.UniqueCodeGeneratorService;
import com.example.trip_sheet_backend.dtos.TripDtos.TripAllotRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripArrivedRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripCountResponseDto;
import com.example.trip_sheet_backend.dtos.TripDtos.TripDispatchRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripPassengerCustomFieldValueRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripCreateRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripDropRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.ManualTripExecuteRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripPartnerVendorAssignRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSupplierAllotRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripOrganisationVendorAssignRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripStartRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripStopRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripStopPassengerRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripLabelAssignRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripUpdateRequestDTO;
import com.example.trip_sheet_backend.models.CustomField;
import com.example.trip_sheet_backend.models.DispatchCenter;
import com.example.trip_sheet_backend.models.Driver;
import com.example.trip_sheet_backend.models.DutyType;
import com.example.trip_sheet_backend.models.Label;
import com.example.trip_sheet_backend.models.DutyType.TypeAirportTransfer;
import com.example.trip_sheet_backend.models.PeopleTenant;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripPassengerCustomFieldValue;
import com.example.trip_sheet_backend.models.TripStop;
import com.example.trip_sheet_backend.models.TripStopPassenger;
import com.example.trip_sheet_backend.models.TripSummary;
import com.example.trip_sheet_backend.models.TripAttention;
import com.example.trip_sheet_backend.models.TripLocationUpdate;
import com.example.trip_sheet_backend.models.UserAccount;
import com.example.trip_sheet_backend.models.VendorDelegationHistory;
import com.example.trip_sheet_backend.models.VendorOrganisation;
import com.example.trip_sheet_backend.models.VendorPartner;
// import com.example.trip_sheet_backend.models.UserAccount;
import com.example.trip_sheet_backend.models.Vehicle;
import com.example.trip_sheet_backend.models.VehicleType;
import com.example.trip_sheet_backend.services.TripBillingService.TripBillingService;
import com.example.trip_sheet_backend.services.TripFeedbackService;
import com.example.trip_sheet_backend.services.TripSosService;
import com.example.trip_sheet_backend.services.RailwayBucketStorageService;
import com.example.trip_sheet_backend.services.TripService.TripCompletionWorkflowService;
import com.example.trip_sheet_backend.services.TripService.TripAttentionService;
import com.example.trip_sheet_backend.repositories.DriverRepository;
import com.example.trip_sheet_backend.repositories.DriverTenantMappingRepository;
import com.example.trip_sheet_backend.repositories.DutyTypeRepository;
import com.example.trip_sheet_backend.repositories.PeopleTenantRepository;
import com.example.trip_sheet_backend.repositories.CustomFieldRepository;
import com.example.trip_sheet_backend.repositories.LabelRepository;
import com.example.trip_sheet_backend.repositories.DispatchCenterRepository;
import com.example.trip_sheet_backend.repositories.TenantRepository;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.repositories.TripSummaryRepository;
import com.example.trip_sheet_backend.repositories.TripLocationUpdateRepository;
import com.example.trip_sheet_backend.repositories.VendorDelegationHistoryRepository;
import com.example.trip_sheet_backend.repositories.VehicleRepository;
import com.example.trip_sheet_backend.repositories.VehicleTypeRepository;
import com.example.trip_sheet_backend.repositories.VendorOrganisationRepository;
import com.example.trip_sheet_backend.repositories.VendorPartnerRepository;
import com.example.trip_sheet_backend.repositories.SupplierDriverVehiclesRepository;
import com.example.trip_sheet_backend.repositories.VehicleTenantMappingRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class TripServiceImp extends BaseServiceImp<Trip, UUID> implements TripService {
  @Autowired
  private TripMailService tripMail;

  private static final Logger log = LoggerFactory.getLogger(TripServiceImp.class);

  private final TripRepository repository;
  private final TenantRepository tenantRepository;

    private final DutyTypeRepository dutyTypeRepository;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final PeopleTenantRepository peopleTenantRepository;
    private final DriverRepository driverRepository;
    private final VehicleRepository vehicleRepository;
    private final CustomFieldRepository customFieldRepository;
    private final LabelRepository labelRepository;
    private final DispatchCenterRepository dispatchCenterRepo;
    private final TripSummaryRepository tripSummaryRepository;
    private final DriverTenantMappingRepository driverTenantMappingRepository;
    private final VendorDelegationHistoryRepository vendorDelegationHistoryRepository;
    private final VendorOrganisationRepository vendorOrganisationRepository;
    private final TripFeedbackService tripFeedbackService;
    private final TripSosService tripSosService;
    private final TripBillingService tripBillingService;
    private final TripCompletionWorkflowService tripCompletionWorkflowService;
    private final UniqueCodeGeneratorService uniqueCodeGeneratorService;
    private final TripRealtimePublisher tripRealtimePublisher;
    private final RailwayBucketStorageService bucketStorage;

    @Autowired
    private VendorPartnerRepository vendorPartnerRepository;
    @Autowired
    private SupplierDriverVehiclesRepository supplierDriverVehiclesRepository;
    @Autowired
    private VehicleTenantMappingRepository vehicleTenantMappingRepository;
    @Autowired
    private TripLocationUpdateRepository tripLocationUpdateRepository;
    @Autowired
    private TripAttentionService tripAttentionService;

    private final ModelMapper mapper;

  @Autowired
  public TripServiceImp(TripRepository repository, TenantRepository tenantRepository, 
    DutyTypeRepository dutyTypeRepository, VehicleTypeRepository vehicleTypeRepository, 
    PeopleTenantRepository peopleTenantRepository, ModelMapper mapper, DriverRepository driverRepository,
      VehicleRepository vehicleRepository, CustomFieldRepository customFieldRepository,
      LabelRepository labelRepository,
      DispatchCenterRepository dispatchCenterRepository, TripSummaryRepository tripSummaryRepository,
      DriverTenantMappingRepository driverTenantMappingRepository,
       VendorDelegationHistoryRepository vendorDelegationHistoryRepository,
       VendorOrganisationRepository vendorOrganisationRepository,
       TripFeedbackService tripFeedbackService, TripBillingService tripBillingService,
      TripCompletionWorkflowService tripCompletionWorkflowService,
      UniqueCodeGeneratorService uniqueCodeGeneratorService,
      TripRealtimePublisher tripRealtimePublisher,
       RailwayBucketStorageService bucketStorage,
       TripSosService tripSosService) {
    super(repository);
    this.repository = repository;
    this.tenantRepository = tenantRepository;
    this.dutyTypeRepository = dutyTypeRepository;
    this.vehicleTypeRepository = vehicleTypeRepository;
    this.mapper = mapper;
    this.peopleTenantRepository = peopleTenantRepository;
    this.driverRepository = driverRepository;
    this.vehicleRepository = vehicleRepository;
    this.customFieldRepository = customFieldRepository;
    this.labelRepository = labelRepository;
    this.dispatchCenterRepo = dispatchCenterRepository;
    this.tripSummaryRepository = tripSummaryRepository;
    this.driverTenantMappingRepository = driverTenantMappingRepository;
    this.vendorDelegationHistoryRepository = vendorDelegationHistoryRepository;
    this.vendorOrganisationRepository = vendorOrganisationRepository;
    this.tripFeedbackService = tripFeedbackService;
    this.tripSosService = tripSosService;
    this.tripBillingService = tripBillingService;
    this.tripCompletionWorkflowService = tripCompletionWorkflowService;
    this.uniqueCodeGeneratorService = uniqueCodeGeneratorService;
    this.tripRealtimePublisher = tripRealtimePublisher;
    this.bucketStorage = bucketStorage;
  }

  public TripServiceImp(TripRepository repository, TenantRepository tenantRepository,
      DutyTypeRepository dutyTypeRepository, VehicleTypeRepository vehicleTypeRepository,
      PeopleTenantRepository peopleTenantRepository, ModelMapper mapper, DriverRepository driverRepository,
      VehicleRepository vehicleRepository, CustomFieldRepository customFieldRepository,
      LabelRepository labelRepository, DispatchCenterRepository dispatchCenterRepository,
      TripSummaryRepository tripSummaryRepository, DriverTenantMappingRepository driverTenantMappingRepository,
      VendorDelegationHistoryRepository vendorDelegationHistoryRepository,
      VendorOrganisationRepository vendorOrganisationRepository, TripFeedbackService tripFeedbackService,
      TripBillingService tripBillingService, TripCompletionWorkflowService tripCompletionWorkflowService,
      UniqueCodeGeneratorService uniqueCodeGeneratorService, TripRealtimePublisher tripRealtimePublisher) {
    this(repository, tenantRepository, dutyTypeRepository, vehicleTypeRepository, peopleTenantRepository, mapper,
        driverRepository, vehicleRepository, customFieldRepository, labelRepository, dispatchCenterRepository,
        tripSummaryRepository, driverTenantMappingRepository, vendorDelegationHistoryRepository,
        vendorOrganisationRepository, tripFeedbackService, tripBillingService, tripCompletionWorkflowService,
        uniqueCodeGeneratorService, tripRealtimePublisher, null, null);
  }

@Override
@Transactional(rollbackFor = Exception.class)
public Trip createTrip(TripCreateRequestDTO createTripDto, Tenant tenant, UUID createdBy) {
  System.out.println("---- DEBUG TRIP CREATE ----");

  if (createTripDto.getCity() == null || createTripDto.getCity().isBlank()) {
    throw new RuntimeException("city is required because trip billing uses city-specific rate cards");
  }

  Tenant organisation = null;
  Tenant associateCustomer = null;
  VendorPartner associateCustomerLink = null;
  if (hasText(createTripDto.getAssociateCustomerId())) {
    if (hasText(createTripDto.getOrganisationId())) {
      throw new RuntimeException("Provide either organisationId or associateCustomerId, not both");
    }
    associateCustomerLink = tripBillingService.resolveAssociateCustomerPartner(
        tenant, UUID.fromString(createTripDto.getAssociateCustomerId()));
    associateCustomer = associateCustomerLink.getPartnerVendor();
  } else if (hasText(createTripDto.getOrganisationId())) {
    organisation = tenantRepository.findById(UUID.fromString(createTripDto.getOrganisationId()))
        .orElseThrow(() -> new RuntimeException("Invalid organisation"));
  } else if (tenant != null && tenant.getTenantType() == Tenant.TenantType.ORGANISATION) {
    organisation = tenant;
  } else {
    throw new RuntimeException("organisationId or associateCustomerId is required");
  }

  if (!hasText(createTripDto.getDutyTypeId())) {
    throw new RuntimeException("dutyTypeId is required");
  }

  DutyType dutyType = dutyTypeRepository.findById(UUID.fromString(createTripDto.getDutyTypeId()))
      .orElseThrow(() -> new RuntimeException("Invalid duty type"));

  if (!hasText(createTripDto.getVehicleTypeId())) {
    throw new RuntimeException("vehicleTypeId is required");
  }

  VehicleType vehicleType = vehicleTypeRepository.findById(UUID.fromString(createTripDto.getVehicleTypeId()))
      .orElseThrow(() -> new RuntimeException("Invalid vehicle type"));

  Driver driver = null;
  if (createTripDto.getDriverId() != null && !createTripDto.getDriverId().isBlank()) {
    driver = driverRepository.findById(UUID.fromString(createTripDto.getDriverId()))
        .orElseThrow(() -> new RuntimeException("Invalid driver"));
  }

  Vehicle vehicle = null;
  if (createTripDto.getVehicleId() != null && !createTripDto.getVehicleId().isBlank()) {
    vehicle = vehicleRepository.findById(UUID.fromString(createTripDto.getVehicleId()))
        .orElseThrow(() -> new RuntimeException("Invalid vehicle"));
  }

  // ✅ Create Trip manually (avoid mapper poisoning)
  Trip trip = new Trip();
  trip.setTripCode(generateTripCode());
  trip.setTripType(createTripDto.getTripType());
  trip.setTripCategory(createTripDto.getTripCategory() == null
      ? Trip.TripCategory.RAC
      : createTripDto.getTripCategory());
  trip.setRecurrenceInterval(createTripDto.getRecurrenceInterval());
  trip.setDaysOfWeek(createTripDto.getDaysOfWeek());
  trip.setRecurrenceFrequency(createTripDto.getRecurrenceFrequency());
  trip.setOrganisation(organisation);
  trip.setClientVendor(associateCustomer);
  trip.setTenant(tenant);
  if (createTripDto.getLabelIds() != null && !createTripDto.getLabelIds().isEmpty()) {
    List<Label> labels = resolveTripLabels(tenant.getId(), createTripDto.getLabelIds());
    trip.setLabels(labels);
    trip.setLabelId(labels.getFirst().getId());
  }
  trip.setDutyType(dutyType);
  trip.setVehicleType(vehicleType);
  trip.setCity(normalizeCity(createTripDto.getCity()));
  trip.setDriver(driver);
  trip.setVehicle(vehicle);
  applyAirportTransferType(trip, dutyType, createTripDto.getAirportTransferType());

  if (createTripDto.getParentTripId() != null && !createTripDto.getParentTripId().isBlank()) {
    Trip parentTrip = repository.findById(UUID.fromString(createTripDto.getParentTripId()))
        .orElseThrow(() -> new RuntimeException("Invalid parent trip"));
    trip.setParentTrip(parentTrip);
  }

  trip.setCreatedBy(createdBy.toString());
  trip.setTripStatus(Trip.TripStatus.CREATED);
  trip.setNotes(createTripDto.getNotes());
  trip.setIsManualTrip(Boolean.TRUE.equals(createTripDto.getIsManualTrip()));
  trip.setPickupTime(createTripDto.getPickupTime());
  trip.setStartDate(createTripDto.getStartDate());
  trip.setEndDate(createTripDto.getEndDate());
  trip.setStartOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
  trip.setEndOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
  trip.setTripStatus(Trip.TripStatus.CREATED);
  // Vendor auto-assign
  if ("VENDOR".equals(tenant.getTenantType().toString())) {
    trip.setVendor(tenant);
  }

  // Vendor override if provided
  if (createTripDto.getVendorId() != null) {
    Tenant vendor = tenantRepository.findById(UUID.fromString(createTripDto.getVendorId()))
        .orElseThrow(() -> new RuntimeException("Invalid vendor"));

    if (associateCustomer != null && (tenant == null || !tenant.getId().equals(vendor.getId()))) {
      throw new RuntimeException("Associate-customer trips must be created by the selected supplier vendor");
    }

    trip.setVendor(vendor);
  }
  validateOwnerAssignment(trip);

  // ✅ Passengers
  List<PeopleTenant> selectedPassengers = new ArrayList<>();
  if (createTripDto.getPassengerIds() != null && !createTripDto.getPassengerIds().isEmpty()) {

    List<UUID> ids = createTripDto.getPassengerIds()
        .stream()
        .map(UUID::fromString)
        .toList();

    List<PeopleTenant> people = peopleTenantRepository.findAllById(ids);

    if (people.size() != ids.size()) {
      throw new RuntimeException("One or more passengers not found");
    }

    if (associateCustomerLink != null) {
      validateAssociateCustomerPeople(people, associateCustomerLink, "passengers");
    }

    // Optional safety: ensure name exists
    people.forEach(p -> {
      if (p.getName() == null) {
        throw new RuntimeException("Passenger name cannot be null: " + p.getId());
      }
    });

    selectedPassengers = people;
    trip.setPassengers(people);
  }

  // ✅ Booker
  if (createTripDto.getBookerId() != null) {
    PeopleTenant booker = peopleTenantRepository.findById(
        UUID.fromString(createTripDto.getBookerId()))
        .orElseThrow(() -> new RuntimeException("Invalid booker"));

    if (booker.getName() == null) {
      throw new RuntimeException("Booker name cannot be null");
    }

    if (associateCustomerLink != null) {
      validateAssociateCustomerPeople(List.of(booker), associateCustomerLink, "booker");
    }

    trip.setBooker(booker);
  }

  // ✅ Stops
  trip.setStops(new ArrayList<>());

  if (createTripDto.getStops() != null) {
    for (TripStopRequestDTO stopDto : createTripDto.getStops()) {

      if (stopDto.getAddressText() == null) {
        throw new RuntimeException("Stop addressText cannot be null");
      }

      TripStop stop = buildTripStop(stopDto, trip, selectedPassengers);
      trip.getStops().add(stop);
    }
  }
  if (!selectedPassengers.isEmpty() && !trip.getStops().isEmpty()) {
    validatePickupStopAssignments(selectedPassengers, trip.getStops());
  }

  // ✅ Passenger custom fields
  trip.setPassengerCustomFieldValues(new ArrayList<>());
  if (createTripDto.getPassengerCustomFieldValues() != null && !createTripDto.getPassengerCustomFieldValues().isEmpty()) {

    if (selectedPassengers.isEmpty()) {
      throw new RuntimeException("passengerIds are required when passengerCustomFieldValues are provided");
    }

    Set<UUID> validPassengerIds = selectedPassengers.stream().map(PeopleTenant::getId).collect(java.util.stream.Collectors.toSet());
    Set<String> payloadDuplicateGuard = new HashSet<>();

    for (TripPassengerCustomFieldValueRequestDTO item : createTripDto.getPassengerCustomFieldValues()) {
      UUID passengerId = UUID.fromString(item.getPassengerId());
      UUID customFieldId = UUID.fromString(item.getCustomFieldId());

      if (!validPassengerIds.contains(passengerId)) {
        throw new RuntimeException("Custom-field value passenger must be present in passengerIds");
      }

      String uniqueKey = passengerId + "::" + customFieldId;
      if (!payloadDuplicateGuard.add(uniqueKey)) {
        throw new RuntimeException("Duplicate custom field provided for same passenger");
      }

      PeopleTenant passenger = selectedPassengers.stream()
          .filter(p -> passengerId.equals(p.getId()))
          .findFirst()
          .orElseThrow(() -> new RuntimeException("Invalid passenger in custom-field values"));

      UUID customFieldTenantId = organisation != null ? organisation.getId() : associateCustomer.getId();
      CustomField customField = customFieldRepository
          .findByIdAndTenant_Id(customFieldId, customFieldTenantId)
          .orElseThrow(() -> new RuntimeException("Invalid custom field for trip client"));
      validateCustomFieldScope(customField, tenant, associateCustomerLink);

      TripPassengerCustomFieldValue valueRow = new TripPassengerCustomFieldValue();
      valueRow.setTrip(trip);
      valueRow.setPassenger(passenger);
      valueRow.setCustomField(customField);
      valueRow.setValue(item.getValue() == null ? null : item.getValue().trim());
      valueRow.setCreatedBy(createdBy.toString());

      trip.getPassengerCustomFieldValues().add(valueRow);
    }
  }

  Trip savedTrip;
  if (trip.getTripType() == Trip.TripType.MULTI_DAY) {
    savedTrip = createMultiDayTrips(trip);
  } else if (trip.getTripType() == Trip.TripType.RECURRING) {
    savedTrip = createRecurringTrips(trip);
  } else {
    savedTrip = repository.save(trip);
    tripRealtimePublisher.publishCreated(savedTrip);
  }
  tripSosService.sendAccessLinksForTrip(savedTrip.getId());
  if (savedTrip.getDriver() != null || savedTrip.getVehicle() != null) {
    tripMail.notifyTrip(savedTrip, TripMailService.Notice.ASSIGNED);
  }
  return savedTrip;
}

@Override
@Transactional(rollbackFor = Exception.class)
public List<Trip> createBulkTrips(List<TripCreateRequestDTO> createTripDtos, Tenant tenant, UUID createdBy) {
  if (createTripDtos == null || createTripDtos.isEmpty()) {
    throw new RuntimeException("Trip list cannot be empty for bulk create");
  }

  List<Trip> createdTrips = new ArrayList<>();
  Trip firstCreatedTrip = null;

  for (TripCreateRequestDTO dto : createTripDtos) {
    Trip createdTrip = createTrip(dto, tenant, createdBy);

    if (firstCreatedTrip == null) {
      firstCreatedTrip = createdTrip;
      createdTrips.add(createdTrip);
      continue;
    }

    createdTrip.setParentTrip(firstCreatedTrip);
    Trip updatedTrip = repository.save(createdTrip);
    tripRealtimePublisher.publishUpdated(updatedTrip);
    createdTrips.add(updatedTrip);
  }

  return createdTrips;
}

@Transactional(rollbackFor = Exception.class)
public Trip updateTrip(UUID tenantId, Tenant tokenTenant, UUID tripId, TripUpdateRequestDTO updateDto, UUID updatedBy) {
  Trip trip = findTripForTenant(tenantId, tripId);
  List<Trip> existingSeriesTrips = isParentSeriesTrip(trip) ? getActiveSeriesTrips(tenantId, trip.getId()) : List.of();
  boolean partnerVendorRestrictedUpdate = isPartnerVendorRestrictedUpdate(tokenTenant, trip);

  if (!partnerVendorRestrictedUpdate && updateDto.getTripType() != null) {
    trip.setTripType(updateDto.getTripType());
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getRecurrenceInterval() != null) {
    trip.setRecurrenceInterval(updateDto.getRecurrenceInterval());
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getDaysOfWeek() != null) {
    trip.setDaysOfWeek(updateDto.getDaysOfWeek());
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getRecurrenceFrequency() != null) {
    trip.setRecurrenceFrequency(updateDto.getRecurrenceFrequency());
  }

  if (!partnerVendorRestrictedUpdate && updateDto.getParentTripId() != null) {
    trip.setParentTrip(resolveParentTrip(updateDto.getParentTripId(), tripId));
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getOrganisationId() != null) {
    trip.setOrganisation(resolveTenant(updateDto.getOrganisationId(), "Invalid organisation"));
    trip.setClientVendor(null);
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getAssociateCustomerId() != null) {
    if (updateDto.getOrganisationId() != null) {
      throw new RuntimeException("Provide either organisationId or associateCustomerId, not both");
    }
    trip.setClientVendor(tripBillingService.resolveAssociateCustomer(
        tokenTenant, UUID.fromString(updateDto.getAssociateCustomerId())));
    trip.setOrganisation(null);
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getVendorId() != null) {
    trip.setVendor(resolveOptionalTenant(updateDto.getVendorId(), "Invalid vendor"));
  }
  if (updateDto.getDriverId() != null) {
    trip.setDriver(resolveOptionalDriver(updateDto.getDriverId()));
  }
  if (updateDto.getVehicleId() != null) {
    trip.setVehicle(resolveOptionalVehicle(updateDto.getVehicleId()));
  }
  if (updateDto.getDriverId() != null || updateDto.getVehicleId() != null || updateDto.getVendorId() != null) {
    validateOwnerAssignment(trip);
  }
  if (updateDto.getDutyTypeId() != null) {
    trip.setDutyType(resolveDutyType(updateDto.getDutyTypeId()));
  }
  if (updateDto.getVehicleTypeId() != null) {
    trip.setVehicleType(resolveVehicleType(updateDto.getVehicleTypeId()));
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getCity() != null) {
    if (updateDto.getCity().isBlank()) {
      throw new RuntimeException("city cannot be blank");
    }
    trip.setCity(normalizeCity(updateDto.getCity()));
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getLabelIds() != null) {
    if (updateDto.getLabelIds().isEmpty()) {
      trip.setLabels(new ArrayList<>());
      trip.setLabelId(null);
    } else {
      List<Label> labels = resolveTripLabels(tenantId, updateDto.getLabelIds());
      trip.setLabels(labels);
      trip.setLabelId(labels.getFirst().getId());
    }
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getDutyTypeId() != null) {
    applyAirportTransferType(trip, trip.getDutyType(), updateDto.getAirportTransferType());
  } else if (updateDto.getAirportTransferType() != null) {
    if (trip.getDutyType() == null) {
      throw new RuntimeException("dutyTypeId is required when airportTransferType is provided");
    }
    applyAirportTransferType(trip, trip.getDutyType(), updateDto.getAirportTransferType());
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getBookerId() != null) {
    trip.setBooker(resolveOptionalPeople(updateDto.getBookerId(), "Invalid booker"));
  }

  if (!partnerVendorRestrictedUpdate && updateDto.getNotes() != null) {
    trip.setNotes(updateDto.getNotes());
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getIsManualTrip() != null) {
    trip.setIsManualTrip(updateDto.getIsManualTrip());
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getPickupTime() != null) {
    trip.setPickupTime(updateDto.getPickupTime());
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getStartDate() != null) {
    trip.setStartDate(updateDto.getStartDate());
  }
  if (!partnerVendorRestrictedUpdate && updateDto.getEndDate() != null) {
    trip.setEndDate(updateDto.getEndDate());
  }

  if (updatedBy != null) {
    trip.setUpdatedBy(updatedBy.toString());
  }

  List<PeopleTenant> effectivePassengers = trip.getPassengers() == null
      ? new ArrayList<>()
      : new ArrayList<>(trip.getPassengers());

  if (!partnerVendorRestrictedUpdate && updateDto.getPassengerIds() != null) {
    effectivePassengers = resolvePassengers(updateDto.getPassengerIds());
    trip.setPassengers(effectivePassengers);
  }

  if (!partnerVendorRestrictedUpdate && updateDto.getStops() != null) {
    replaceStops(trip, updateDto.getStops(), effectivePassengers);
  }
  if (!partnerVendorRestrictedUpdate
      && (updateDto.getPassengerIds() != null || updateDto.getStops() != null)
      && !effectivePassengers.isEmpty()) {
    validatePickupStopAssignments(effectivePassengers, trip.getStops());
  }

  if (trip.getClientVendor() != null && trip.getTenant() != null) {
    VendorPartner associateCustomerLink = tripBillingService.resolveAssociateCustomerPartner(
        trip.getTenant(), trip.getClientVendor().getId());
    validateAssociateCustomerPeople(effectivePassengers, associateCustomerLink, "passengers");
    if (trip.getBooker() != null) {
      validateAssociateCustomerPeople(List.of(trip.getBooker()), associateCustomerLink, "booker");
    }
  }

  if (!partnerVendorRestrictedUpdate && updateDto.getPassengerCustomFieldValues() != null) {
    replacePassengerCustomFieldValues(trip, effectivePassengers, updateDto.getPassengerCustomFieldValues());
  }

  if (isParentSeriesTrip(trip)) {
    return updateParentSeriesTrip(trip, existingSeriesTrips, updateDto, updatedBy);
  }

  Trip savedTrip = repository.save(trip);
  tripAttentionService.clearResolvedReasons(savedTrip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  boolean assignmentOnly = updateDto.getPickupTime() == null && updateDto.getStartDate() == null
      && (updateDto.getDriverId() != null || updateDto.getVehicleId() != null);
  tripMail.notifyTrip(savedTrip, assignmentOnly
      ? TripMailService.Notice.ASSIGNED : TripMailService.Notice.UPDATED);
  return savedTrip;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip markTripAsManual(UUID tenantId, UUID tripId, UUID updatedBy) {
  Trip trip = findTripForTenant(tenantId, tripId);
  trip.setIsManualTrip(true);
  if (updatedBy != null) {
    trip.setUpdatedBy(updatedBy.toString());
  }

  Trip savedTrip = repository.save(trip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  return savedTrip;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip assignLabelToTrip(
    Tenant tokenTenant,
    UUID tokenTenantId,
    UUID tripId,
    TripLabelAssignRequestDTO payload,
    UUID updatedBy
) {
  if (tokenTenant == null || tokenTenantId == null) {
    throw new RuntimeException("Tenant not found in token");
  }

  Trip trip = findTripForTenant(tokenTenantId, tripId);

  if (payload == null || payload.getLabelIds() == null) {
    trip.setLabels(new ArrayList<>());
    trip.setLabelId(null);
  } else if (payload.getLabelIds().isEmpty()) {
    trip.setLabels(new ArrayList<>());
    trip.setLabelId(null);
  } else {
    List<Label> labels = resolveTripLabels(tokenTenantId, payload.getLabelIds());
    trip.setLabels(labels);
    trip.setLabelId(labels.getFirst().getId());
  }

  if (updatedBy != null) {
    trip.setUpdatedBy(updatedBy.toString());
  }

  Trip savedTrip = repository.save(trip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  return savedTrip;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip assignTripToPartnerVendor(
    Tenant tokenTenant,
    UUID tokenTenantId,
    UUID tripId,
    TripPartnerVendorAssignRequestDTO payload,
    UUID updatedBy
) {
  if (tokenTenant == null || tokenTenantId == null) {
    throw new RuntimeException("Tenant not found in token");
  }
  if (tokenTenant.getTenantType() != Tenant.TenantType.VENDOR) {
    throw new RuntimeException("Only vendor can assign trip to partner vendor");
  }

  Trip trip = findTripForTenant(tokenTenantId, tripId);

  if (trip.getVendor() == null || !tokenTenantId.equals(trip.getVendor().getId())) {
    throw new RuntimeException("Only current vendor can delegate this trip");
  }

  Tenant partnerVendor = resolveTenant(payload.getPartnerVendorId(), "Invalid partner vendor");
  if (partnerVendor.getTenantType() != Tenant.TenantType.VENDOR) {
    throw new RuntimeException("Partner vendor must be a vendor tenant");
  }
  if (partnerVendor.getId().equals(tokenTenantId)) {
    throw new RuntimeException("Partner vendor must be different from current vendor");
  }

  Tenant currentVendor = trip.getVendor();
  trip.setPreviousVendor(currentVendor);
  trip.setAssignedByVendor(currentVendor);
  trip.setVendor(partnerVendor);
  validateOwnerAssignment(trip);
  trip.setIsShareToPartner(Boolean.TRUE.equals(payload.getIsShareToPartner()));
  trip.setPartnerResponseStatus(Boolean.TRUE.equals(payload.getIsShareToPartner())
      ? Trip.PartnerResponseStatus.PENDING
      : Trip.PartnerResponseStatus.NOT_SHARED);
  if (updatedBy != null) {
    trip.setUpdatedBy(updatedBy.toString());
  }

  Trip savedTrip = repository.save(trip);

  VendorDelegationHistory history = new VendorDelegationHistory();
  history.setTrip(savedTrip);
  history.setFromVendor(currentVendor);
  history.setToVendor(partnerVendor);
  history.setDelegatedAt(LocalDateTime.now());
  history.setDelegationStatus(savedTrip.getTripStatus());
  history.setResponseStatus(Boolean.TRUE.equals(payload.getIsShareToPartner())
      ? VendorDelegationHistory.ResponseStatus.PENDING
      : VendorDelegationHistory.ResponseStatus.NOT_SHARED);
  if (updatedBy != null) {
    history.setCreatedBy(updatedBy.toString());
    history.setUpdatedBy(updatedBy.toString());
  }
  VendorDelegationHistory savedHistory = vendorDelegationHistoryRepository.save(history);
  tripBillingService.createDelegationFinancialSnapshot(savedTrip, savedHistory);
  tripRealtimePublisher.publishUpdated(savedTrip);

  return savedTrip;
}

public List<Trip> findPendingSharedTrips(UUID partnerVendorId) {
  return vendorDelegationHistoryRepository
      .findByToVendor_IdAndResponseStatusAndIsDeletedFalseOrderByDelegatedAtAsc(
          partnerVendorId, VendorDelegationHistory.ResponseStatus.PENDING)
      .stream().map(VendorDelegationHistory::getTrip).toList();
}

@Transactional(rollbackFor = Exception.class)
public Trip respondToSharedTrip(UUID partnerVendorId, UUID tripId, boolean accepted, UUID updatedBy) {
  Trip trip = repository.findById(tripId)
      .orElseThrow(() -> new RuntimeException("Trip not found"));
  if (trip.getVendor() == null || !partnerVendorId.equals(trip.getVendor().getId())
      || trip.getAssignedByVendor() == null || !Boolean.TRUE.equals(trip.getIsShareToPartner())) {
    throw new RuntimeException("Shared trip not found for this partner vendor");
  }
  if (trip.getPartnerResponseStatus() != Trip.PartnerResponseStatus.PENDING) {
    throw new RuntimeException("This shared trip has already been answered");
  }
  VendorDelegationHistory delegation = vendorDelegationHistoryRepository
      .findFirstByTrip_IdAndToVendor_IdAndIsDeletedFalseOrderByDelegatedAtDesc(tripId, partnerVendorId)
      .orElseThrow(() -> new RuntimeException("Trip delegation not found"));
  if (delegation.getResponseStatus() != VendorDelegationHistory.ResponseStatus.PENDING) {
    throw new RuntimeException("This shared trip has already been answered");
  }
  delegation.setResponseStatus(accepted
      ? VendorDelegationHistory.ResponseStatus.ACCEPTED
      : VendorDelegationHistory.ResponseStatus.DECLINED);
  delegation.setDelegationStatus(trip.getTripStatus());
  vendorDelegationHistoryRepository.save(delegation);
  trip.setPartnerResponseStatus(accepted
      ? Trip.PartnerResponseStatus.ACCEPTED
      : Trip.PartnerResponseStatus.DECLINED);
  if (updatedBy != null) {
    trip.setUpdatedBy(updatedBy.toString());
  }
  Trip savedTrip = repository.save(trip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  return savedTrip;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip assignVendorToTrip(
    Tenant tokenTenant,
    UUID tokenTenantId,
    UUID tripId,
    TripOrganisationVendorAssignRequestDTO payload,
    UUID updatedBy
) {
  if (tokenTenant == null || tokenTenantId == null) {
    throw new RuntimeException("Tenant not found in token");
  }
  if (tokenTenant.getTenantType() != Tenant.TenantType.ORGANISATION) {
    throw new RuntimeException("Only organisation tenant can assign vendor to trip");
  }

  Trip trip = findTripForTenant(tokenTenantId, tripId);

  if (trip.getOrganisation() == null || !tokenTenantId.equals(trip.getOrganisation().getId())) {
    throw new RuntimeException("Only organisation that created this trip can assign vendor");
  }

  Tenant selectedVendor = resolveTenant(payload.getVendorId(), "Invalid vendor");
  if (selectedVendor.getTenantType() != Tenant.TenantType.VENDOR) {
    throw new RuntimeException("Selected tenant must be a vendor tenant");
  }

  trip.setVendor(selectedVendor);
  validateOwnerAssignment(trip);
  if (updatedBy != null) {
    trip.setUpdatedBy(updatedBy.toString());
  }

  Trip savedTrip = repository.save(trip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  return savedTrip;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip allotTripToSupplier(Tenant tokenTenant, UUID tokenTenantId, UUID tripId,
    TripSupplierAllotRequestDTO payload, UUID updatedBy) {
  if (tokenTenant == null || tokenTenant.getTenantType() != Tenant.TenantType.VENDOR
      || tokenTenantId == null || !tokenTenantId.equals(tokenTenant.getId())) {
    throw new RuntimeException("Vendor tenant context is required");
  }
  if (payload == null || payload.getSupplierId() == null || payload.getVehicleId() == null
      || payload.getDriverId() == null) {
    throw new RuntimeException("supplierId, vehicleId, and driverId are required");
  }

  Trip trip = findTripForTenant(tokenTenantId, tripId);
  ensureTripStatus(trip, Trip.TripStatus.CREATED, Trip.TripStatus.CONFIRMED);
  if (trip.getVendor() == null || !tokenTenantId.equals(trip.getVendor().getId())) {
    throw new RuntimeException("Only the vendor currently assigned to the trip can allot it to a supplier");
  }

  Tenant supplier = tenantRepository.findById(payload.getSupplierId())
      .filter(candidate -> candidate.getTenantType() == Tenant.TenantType.VENDOR)
      .orElseThrow(() -> new RuntimeException("Supplier vendor not found"));
  VendorPartner supplierLink = vendorPartnerRepository.findByPrimaryVendorAndPartnerVendor(tokenTenant, supplier)
      .filter(link -> !Boolean.TRUE.equals(link.getIsDeleted()))
      .filter(link -> !Boolean.FALSE.equals(link.getIsActive()))
      .filter(link -> Boolean.TRUE.equals(link.getIsAssociateSupplier())
          || link.getContractStatus() == VendorPartner.ContractStatus.ACTIVE)
      .orElseThrow(() -> new RuntimeException("Selected vendor is not an active supplier or partner of this vendor"));

  DispatchCenter dispatchCenter = payload.getDispatchId() == null ? trip.getDispatchCenter() : dispatchCenterRepo
      .findByIdAndTenant_IdAndIsDeletedFalse(payload.getDispatchId(), tokenTenantId)
      .orElseThrow(() -> new RuntimeException("Dispatch center is not linked to the current vendor"));

  Driver driver = driverRepository.findById(payload.getDriverId())
      .orElseThrow(() -> new RuntimeException("Driver not found"));
  boolean driverListedForSupplier = supplierDriverVehiclesRepository
      .existsByPrimaryVendor_IdAndPartnerVendor_IdAndDriver_IdAndTypeAndIsDeletedFalse(
          tokenTenantId, supplier.getId(), driver.getId(), com.example.trip_sheet_backend.models.SupplierDriverVehicles.Type.DRIVER);
  if (!driverListedForSupplier) {
    throw new RuntimeException("Driver is not registered for the selected supplier");
  }

  var supplierVehicle = supplierDriverVehiclesRepository
      .findByIdAndPrimaryVendor_IdAndPartnerVendor_IdAndTypeAndIsDeletedFalse(
          payload.getVehicleId(), tokenTenantId, supplier.getId(),
          com.example.trip_sheet_backend.models.SupplierDriverVehicles.Type.VEHICLE)
      .orElseThrow(() -> new RuntimeException("Vehicle is not registered for the selected supplier"));
  Vehicle vehicle = vehicleRepository.findByVehicleNumberAndTenant_Id(
      supplierVehicle.getVehicleNumber(), supplier.getId());
  if (vehicle != null) {
    vehicleTenantMappingRepository.findByTenant_IdAndVehicle_Id(supplier.getId(), vehicle.getId())
      .filter(mapping -> !Boolean.TRUE.equals(mapping.getIsDeleted()))
      .filter(mapping -> !Boolean.FALSE.equals(mapping.getActive()))
      .orElseThrow(() -> new RuntimeException("Vehicle is not linked to the selected supplier"));
  }

  trip.setPreviousVendor(trip.getVendor());
  trip.setAssignedByVendor(tokenTenant);
  trip.setVendor(supplierLink.getPartnerVendor());
  trip.setDriver(driver);
  if (vehicle == null) {
    trip.assignSupplierVehicle(supplierVehicle);
  } else {
    trip.setVehicle(vehicle);
  }
  validateOwnerAssignment(trip);
  trip.setDispatchCenter(dispatchCenter);
  trip.setTripStatus(Trip.TripStatus.ALLOTTED);
  syncCurrentDelegationStatus(trip);
  if (updatedBy != null) {
    trip.setUpdatedBy(updatedBy.toString());
  }
  Trip savedTrip = repository.save(trip);
  tripAttentionService.clearResolvedReasons(savedTrip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  tripMail.notifyTrip(savedTrip, TripMailService.Notice.ASSIGNED);
  return savedTrip;
}

@Override
@Transactional(readOnly = true)
public List<Trip> getParentAndChildTrips(UUID tenantId, UUID tripId) {
  Trip selectedTrip = findByIdResource(tenantId, tripId);
  if (selectedTrip == null) {
    return List.of();
  }

  Trip rootTrip = selectedTrip;
  while (rootTrip.getParentTrip() != null) {
    rootTrip = rootTrip.getParentTrip();
  }

  UUID rootTripId = rootTrip.getId();
  List<Trip> relatedTrips = new ArrayList<>(repository.findAll((root, query, cb) -> {
    query.distinct(true);

    var tenantPredicate = cb.conjunction();
    if (tenantId != null) {
      try {
        tenantPredicate = cb.equal(root.join("tenant").get("id"), tenantId);
      } catch (Exception ignored) {
        tenantPredicate = cb.conjunction();
      }
    }

    var rootPredicate = cb.equal(root.get("id"), rootTripId);
    var childPredicate = cb.equal(root.join("parentTrip", JoinType.LEFT).get("id"), rootTripId);

    return cb.and(tenantPredicate, cb.or(rootPredicate, childPredicate));
  }, Pageable.unpaged()).getContent());

  relatedTrips.sort(Comparator.comparing(trip -> trip.getPickupTime() != null ? trip.getPickupTime() : Long.MAX_VALUE));

  return relatedTrips;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip splitChildTrip(UUID tenantId, UUID tripId) {
  Trip trip = findByIdResource(tenantId, tripId);
  if (trip == null) {
    throw new RuntimeException("Trip not found");
  }

  if (trip.getParentTrip() == null) {
    throw new RuntimeException("Cannot split a parent trip. Only child trips can be detached from their parent.");
  }

  trip.setParentTrip(null);
  Trip savedTrip = repository.save(trip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  return savedTrip;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip deleteTrip(UUID tenantId, UUID tripId, UUID deletedBy) {
  Trip trip = findTripForTenant(tenantId, tripId);
  softDeleteTrip(trip, deletedBy);
  Trip deletedTrip = repository.save(trip);
  tripRealtimePublisher.publishDeleted(deletedTrip);
  tripMail.notifyTrip(deletedTrip, TripMailService.Notice.CANCELLED);
  return deletedTrip;
}

@Override
public Page<Trip> searchResourcesWithGlobalSearch(UUID tenantId, Map<String, Object> filters, String globalSearch, Pageable pageable) {
  List<String> globalSearchTerms = globalSearch == null || globalSearch.isBlank()
      ? List.of()
      : List.of(globalSearch.trim());
  return searchResourcesWithGlobalSearch(tenantId, filters, globalSearchTerms, pageable);
}

public Page<Trip> searchResourcesWithGlobalSearch(UUID tenantId, Map<String, Object> filters, List<String> globalSearchTerms, Pageable pageable) {
  Specification<Trip> spec = (root, query, cb) -> {
    query.distinct(true);
    List<Predicate> predicates = new ArrayList<>();

    if (tenantId != null) {
      List<Predicate> tenantVisibilityPredicates = new ArrayList<>();
      try {
        tenantVisibilityPredicates.add(cb.equal(root.join("tenant", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}
      try {
        tenantVisibilityPredicates.add(cb.equal(root.join("organisation", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}
      try {
        Join<Object, Object> vendorJoin = root.join("vendor", JoinType.LEFT);
        Join<Object, Object> assignedByVendorJoin = root.join("assignedByVendor", JoinType.LEFT);
        Predicate originalVendorAssignment = cb.or(
            cb.isNull(assignedByVendorJoin.get("id")),
            cb.equal(assignedByVendorJoin.get("id"), tenantId));
        Predicate explicitlySharedWithPartner = cb.and(
            cb.isTrue(root.get("isShareToPartner")),
            cb.equal(root.get("partnerResponseStatus"), Trip.PartnerResponseStatus.ACCEPTED));
        tenantVisibilityPredicates.add(cb.and(
            cb.equal(vendorJoin.get("id"), tenantId),
            cb.or(originalVendorAssignment, explicitlySharedWithPartner)));
      } catch (Exception ignored) {}
      try {
        tenantVisibilityPredicates.add(cb.equal(root.join("assignedByVendor", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}
      try {
        tenantVisibilityPredicates.add(cb.equal(root.join("previousVendor", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}
      try {
        tenantVisibilityPredicates.add(cb.equal(root.join("clientVendor", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}

      if (!tenantVisibilityPredicates.isEmpty()) {
        predicates.add(cb.or(tenantVisibilityPredicates.toArray(new Predicate[0])));
      }
    }

    if (globalSearchTerms != null && !globalSearchTerms.isEmpty()) {
      List<Predicate> combinedSearchPredicates = new ArrayList<>();
      for (String searchTerm : globalSearchTerms) {
        if (searchTerm == null || searchTerm.isBlank()) {
          continue;
        }

        String searchLower = "%" + searchTerm.toLowerCase() + "%";
        String[] searchFields = {"tripCode", "notes"};
        for (String field : searchFields) {
          try {
            combinedSearchPredicates.add(cb.like(cb.lower(root.get(field).as(String.class)), searchLower));
          } catch (Exception ignored) {}
        }
        try {
          Join<Object, Object> driverJoin = root.join("driver", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(driverJoin.get("fullName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> vehicleJoin = root.join("vehicle", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(vehicleJoin.get("vehicleNumber").as(String.class)), searchLower));
          var supplierJoin = root.join("supplierVehicle", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(supplierJoin.get("vehicleNumber").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> bookerJoin = root.join("booker", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(bookerJoin.get("name").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> passengersJoin = root.join("passengers", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(passengersJoin.get("name").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> orgJoin = root.join("organisation", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(orgJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> clientVendorJoin = root.join("clientVendor", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(clientVendorJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> tenantJoin = root.join("tenant", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(tenantJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> vendorJoin = root.join("vendor", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(vendorJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> assignedByVendorJoin = root.join("assignedByVendor", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(assignedByVendorJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> previousVendorJoin = root.join("previousVendor", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(previousVendorJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> dutyTypeJoin = root.join("dutyType", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(dutyTypeJoin.get("name").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> vehicleTypeJoin = root.join("vehicleType", JoinType.LEFT);
          combinedSearchPredicates.add(cb.like(cb.lower(vehicleTypeJoin.get("defaultName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
      }

      if (!combinedSearchPredicates.isEmpty()) {
        predicates.add(cb.or(combinedSearchPredicates.toArray(new Predicate[0])));
      }
    }

    if (filters != null) {
      Object needsAttentionFilter = filters.get("needsAttention");
      if (needsAttentionFilter != null && !needsAttentionFilter.toString().isBlank()) {
        String normalizedNeedsAttention = needsAttentionFilter.toString().trim();
        if (!normalizedNeedsAttention.equalsIgnoreCase("true")
            && !normalizedNeedsAttention.equalsIgnoreCase("false")) {
          throw new IllegalArgumentException("Invalid needsAttention: " + needsAttentionFilter);
        }
        boolean needsAttention = Boolean.parseBoolean(normalizedNeedsAttention);
        Subquery<Integer> attentionExists = query.subquery(Integer.class);
        jakarta.persistence.criteria.Root<TripAttention> attentionRoot = attentionExists.from(TripAttention.class);
        attentionExists.select(cb.literal(1))
            .where(cb.equal(attentionRoot.get("trip").get("id"), root.get("id")));
        predicates.add(needsAttention ? cb.exists(attentionExists) : cb.not(cb.exists(attentionExists)));
      }

      Object tripStatusFilter = filters.get("tripStatus");
      if (tripStatusFilter != null && !tripStatusFilter.toString().isBlank()) {
        try {
          Trip.TripStatus status = tripStatusFilter instanceof Trip.TripStatus value
              ? value
              : Trip.TripStatus.valueOf(tripStatusFilter.toString().trim().toUpperCase(Locale.ROOT));
          predicates.add(cb.equal(root.get("tripStatus"), status));
        } catch (IllegalArgumentException ex) {
          throw new IllegalArgumentException("Invalid tripStatus: " + tripStatusFilter, ex);
        }
      }
      try {
        Object tripCategoryFilter = filters.get("tripCategory");
        if (tripCategoryFilter != null && !tripCategoryFilter.toString().isBlank()) {
          Trip.TripCategory category = tripCategoryFilter instanceof Trip.TripCategory value
              ? value
              : Trip.TripCategory.valueOf(tripCategoryFilter.toString().trim().toUpperCase(Locale.ROOT));
          predicates.add(cb.equal(root.get("tripCategory"), category));
        }
      } catch (Exception ignored) {}
      try {
        Long startDateFilter = parseLongValue(filters.get("startDate"));
        if (startDateFilter != null) {
          predicates.add(cb.greaterThanOrEqualTo(root.get("startDate"), startDateFilter));
        }
      } catch (Exception ignored) {}
      try {
        Long endDateFilter = parseLongValue(filters.get("endDate"));
        if (endDateFilter != null) {
          predicates.add(cb.lessThanOrEqualTo(root.get("endDate"), endDateFilter));
        }
      } catch (Exception ignored) {}
      try {
        Object customFieldIdFilter = filters.get("customFieldId");
        if (customFieldIdFilter != null && !customFieldIdFilter.toString().isBlank()) {
          Join<Object, Object> passengerCustomValuesJoin = root.join("passengerCustomFieldValues", JoinType.LEFT);
          Join<Object, Object> customFieldJoin = passengerCustomValuesJoin.join("customField", JoinType.LEFT);
          predicates.add(cb.equal(customFieldJoin.get("id"), UUID.fromString(customFieldIdFilter.toString())));
        }
      } catch (Exception ignored) {}
      try {
        Object customFieldValueFilter = filters.get("customFieldValue");
        if (customFieldValueFilter != null && !customFieldValueFilter.toString().isBlank()) {
          Join<Object, Object> passengerCustomValuesJoin = root.join("passengerCustomFieldValues", JoinType.LEFT);
          predicates.add(cb.like(
              cb.lower(passengerCustomValuesJoin.get("value").as(String.class)),
              "%" + customFieldValueFilter.toString().toLowerCase() + "%"));
        }
      } catch (Exception ignored) {}
      try {
        Object customFieldPassengerIdFilter = filters.get("customFieldPassengerId");
        if (customFieldPassengerIdFilter != null && !customFieldPassengerIdFilter.toString().isBlank()) {
          Join<Object, Object> passengerCustomValuesJoin = root.join("passengerCustomFieldValues", JoinType.LEFT);
          Join<Object, Object> passengerJoin = passengerCustomValuesJoin.join("passenger", JoinType.LEFT);
          predicates.add(cb.equal(passengerJoin.get("id"), UUID.fromString(customFieldPassengerIdFilter.toString())));
        }
      } catch (Exception ignored) {}
    }

    predicates.add(cb.equal(root.get("isDeleted"), false));
    return cb.and(predicates.toArray(new Predicate[0]));
  };

  Page<Trip> trips = repository.findAll(spec, pageable);
  initializePassengerCustomFieldValues(trips.getContent());
  return trips;
}

@Override
public Page<Trip> findByDriverOrCreatedBy(UUID tenantId, UUID driverId, Map<String, Object> filters, Pageable pageable) {
  return findByDriverOrCreatedBy(tenantId, driverId, filters, List.of(), pageable);
}

public Page<Trip> findByDriverOrCreatedBy(UUID tenantId, UUID driverId, Map<String, Object> filters, List<String> globalSearchTerms, Pageable pageable) {
  Specification<Trip> spec = (root, query, cb) -> {
    query.distinct(true);
    List<Predicate> preds = new ArrayList<>();
    if (tenantId != null) {
      List<Predicate> tenantPreds = new ArrayList<>();
      try {
        tenantPreds.add(cb.equal(root.join("tenant", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}
      try {
        tenantPreds.add(cb.equal(root.join("organisation", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}
      try {
        tenantPreds.add(cb.equal(root.join("vendor", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}
      try {
        tenantPreds.add(cb.equal(root.join("assignedByVendor", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}
      try {
        tenantPreds.add(cb.equal(root.join("previousVendor", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}
      try {
        tenantPreds.add(cb.equal(root.join("clientVendor", JoinType.LEFT).get("id"), tenantId));
      } catch (Exception ignored) {}

      if (!tenantPreds.isEmpty()) {
        preds.add(cb.or(tenantPreds.toArray(new Predicate[0])));
      }
    }

    if (globalSearchTerms != null && !globalSearchTerms.isEmpty()) {
      List<Predicate> searchPredicates = new ArrayList<>();
      for (String searchTerm : globalSearchTerms) {
        if (searchTerm == null || searchTerm.isBlank()) {
          continue;
        }

        String searchLower = "%" + searchTerm.toLowerCase() + "%";
        try {
          searchPredicates.add(cb.like(cb.lower(root.get("tripCode").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> passengersJoin = root.join("passengers", JoinType.LEFT);
          searchPredicates.add(cb.like(cb.lower(passengersJoin.get("name").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> orgJoin = root.join("organisation", JoinType.LEFT);
          searchPredicates.add(cb.like(cb.lower(orgJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> clientVendorJoin = root.join("clientVendor", JoinType.LEFT);
          searchPredicates.add(cb.like(cb.lower(clientVendorJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> vendorJoin = root.join("vendor", JoinType.LEFT);
          searchPredicates.add(cb.like(cb.lower(vendorJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> tenantJoin = root.join("tenant", JoinType.LEFT);
          searchPredicates.add(cb.like(cb.lower(tenantJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> assignedByVendorJoin = root.join("assignedByVendor", JoinType.LEFT);
          searchPredicates.add(cb.like(cb.lower(assignedByVendorJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
        try {
          Join<Object, Object> previousVendorJoin = root.join("previousVendor", JoinType.LEFT);
          searchPredicates.add(cb.like(cb.lower(previousVendorJoin.get("tenantName").as(String.class)), searchLower));
        } catch (Exception ignored) {}
      }

      if (!searchPredicates.isEmpty()) {
        preds.add(cb.or(searchPredicates.toArray(new Predicate[0])));
      }
    }

    if (filters != null) {
      try {
        Long startDateFilter = parseLongValue(filters.get("startDate"));
        if (startDateFilter != null) {
          preds.add(cb.greaterThanOrEqualTo(root.get("startDate"), startDateFilter));
        }
      } catch (Exception ignored) {}
      try {
        Long endDateFilter = parseLongValue(filters.get("endDate"));
        if (endDateFilter != null) {
          preds.add(cb.lessThanOrEqualTo(root.get("endDate"), endDateFilter));
        }
      } catch (Exception ignored) {}
    }

    try {
      Join<Object,Object> driverJoin = root.join("driver", JoinType.LEFT);
      Predicate byDriver = cb.equal(driverJoin.get("id"), driverId);
      Predicate byCreator = cb.equal(root.get("createdBy"), driverId.toString());
      preds.add(cb.or(byDriver, byCreator));
    } catch (Exception ignored) {
      preds.add(cb.equal(root.get("createdBy"), driverId.toString()));
    }

    preds.add(cb.equal(root.get("isDeleted"), false));
    return cb.and(preds.toArray(new Predicate[0]));
  };
  Page<Trip> trips = repository.findAll(spec, pageable);
  initializePassengerCustomFieldValues(trips.getContent());
  return trips;
}

private void initializePassengerCustomFieldValues(List<Trip> trips) {
  if (trips == null) {
    return;
  }

  for (Trip trip : trips) {
    if (trip == null || trip.getPassengerCustomFieldValues() == null) {
      continue;
    }

    trip.getPassengerCustomFieldValues().size();
    for (TripPassengerCustomFieldValue value : trip.getPassengerCustomFieldValues()) {
      if (value == null) {
        continue;
      }
      value.getPassenger();
      value.getCustomField();
    }
  }
}

private Trip createMultiDayTrips(Trip templateTrip) {
  if (templateTrip.getStartDate() == null || templateTrip.getEndDate() == null) {
    throw new RuntimeException("startDate and endDate are required for MULTI_DAY trip");
  }

  LocalDate start = Instant.ofEpochSecond(templateTrip.getStartDate())
      .atZone(ZoneOffset.UTC)
      .toLocalDate();
  LocalDate end = Instant.ofEpochSecond(templateTrip.getEndDate())
      .atZone(ZoneOffset.UTC)
      .toLocalDate();

  if (end.isBefore(start)) {
    throw new RuntimeException("endDate must be greater than or equal to startDate for MULTI_DAY trip");
  }

  Trip firstTrip = null;
  Trip seriesParentTrip = null;

  LocalDate current = start;
  while (!current.isAfter(end)) {
    Trip dailyTrip = cloneTripTemplate(templateTrip);
    long tripDateTimeEpoch = buildTripDateTimeEpoch(current, templateTrip.getPickupTime());

    dailyTrip.setStartDate(tripDateTimeEpoch);
    dailyTrip.setEndDate(tripDateTimeEpoch);
    dailyTrip.setPickupTime(tripDateTimeEpoch);
    dailyTrip.setParentTrip(seriesParentTrip);
    dailyTrip.setTripStatus(Trip.TripStatus.CREATED);
    dailyTrip.setStartOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
    dailyTrip.setEndOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
    dailyTrip.setTripCode(uniqueCodeGeneratorService.generateUniqueNumericCode(8,
      repository::existsByTripCode));

    Trip savedTrip = repository.save(dailyTrip);
    tripRealtimePublisher.publishCreated(savedTrip);
    if (firstTrip == null) {
      firstTrip = savedTrip;
      seriesParentTrip = savedTrip;
    }
    current = current.plusDays(1);
  }

  return firstTrip;
}

private Trip createRecurringTrips(Trip templateTrip) {
  if (templateTrip.getStartDate() == null || templateTrip.getEndDate() == null) {
    throw new RuntimeException("startDate and endDate are required for RECURRING trip");
  }
  if (templateTrip.getRecurrenceFrequency() == null) {
    throw new RuntimeException("recurrenceFrequency is required for RECURRING trip");
  }
  if (templateTrip.getRecurrenceInterval() == null || templateTrip.getRecurrenceInterval() < 1) {
    throw new RuntimeException("recurrenceInterval must be at least 1 for RECURRING trip");
  }

  LocalDate start = Instant.ofEpochSecond(templateTrip.getStartDate())
      .atZone(ZoneOffset.UTC)
      .toLocalDate();
  LocalDate end = Instant.ofEpochSecond(templateTrip.getEndDate())
      .atZone(ZoneOffset.UTC)
      .toLocalDate();

  if (end.isBefore(start)) {
    throw new RuntimeException("endDate must be greater than or equal to startDate for RECURRING trip");
  }

  Set<DayOfWeekValue> allowedDays = parseAllowedDays(templateTrip.getDaysOfWeek(), templateTrip.getRecurrenceFrequency());

  Trip firstTrip = null;
  Trip seriesParentTrip = null;

  if (templateTrip.getRecurrenceFrequency() == Trip.RecurrenceFrequency.MONTHLY) {
    LocalDate current = start;
    while (!current.isAfter(end)) {
      Trip recurringTrip = cloneTripTemplate(templateTrip);
      long tripDateTimeEpoch = buildTripDateTimeEpoch(current, templateTrip.getPickupTime());

      recurringTrip.setStartDate(tripDateTimeEpoch);
      recurringTrip.setEndDate(tripDateTimeEpoch);
      recurringTrip.setPickupTime(tripDateTimeEpoch);
      recurringTrip.setParentTrip(seriesParentTrip);
      recurringTrip.setTripStatus(Trip.TripStatus.CREATED);
      recurringTrip.setStartOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
      recurringTrip.setEndOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
      recurringTrip.setTripCode(uniqueCodeGeneratorService.generateUniqueNumericCode(8,
        repository::existsByTripCode));

      Trip savedTrip = repository.save(recurringTrip);
      tripRealtimePublisher.publishCreated(savedTrip);
      if (firstTrip == null) {
        firstTrip = savedTrip;
        seriesParentTrip = savedTrip;
      }
      current = current.plusMonths(templateTrip.getRecurrenceInterval());
    }
    return firstTrip;
  }

  LocalDate cursor = start;
  while (!cursor.isAfter(end)) {
    long weeksFromStart = ChronoUnit.WEEKS.between(start, cursor);
    boolean matchesInterval = weeksFromStart % templateTrip.getRecurrenceInterval() == 0;

    if (matchesInterval && allowedDays.contains(DayOfWeekValue.from(cursor.getDayOfWeek()))) {
      Trip recurringTrip = cloneTripTemplate(templateTrip);
      long tripDateTimeEpoch = buildTripDateTimeEpoch(cursor, templateTrip.getPickupTime());

      recurringTrip.setStartDate(tripDateTimeEpoch);
      recurringTrip.setEndDate(tripDateTimeEpoch);
      recurringTrip.setPickupTime(tripDateTimeEpoch);
      recurringTrip.setParentTrip(seriesParentTrip);
      recurringTrip.setTripStatus(Trip.TripStatus.CREATED);
      recurringTrip.setStartOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
      recurringTrip.setEndOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
      recurringTrip.setTripCode(uniqueCodeGeneratorService.generateUniqueNumericCode(8,
        repository::existsByTripCode));
      Trip savedTrip = repository.save(recurringTrip);
      tripRealtimePublisher.publishCreated(savedTrip);
      if (firstTrip == null) {
        firstTrip = savedTrip;
        seriesParentTrip = savedTrip;
      }
    }

    cursor = cursor.plusDays(1);
  }

  return firstTrip;
}

private Trip updateParentSeriesTrip(
    Trip rootTrip,
    List<Trip> existingSeriesTrips,
    TripUpdateRequestDTO updateDto,
    UUID updatedBy
) {
  if (rootTrip.getTripType() != Trip.TripType.MULTI_DAY && rootTrip.getTripType() != Trip.TripType.RECURRING) {
    return repository.save(rootTrip);
  }

  long seriesStart = updateDto.getStartDate() != null
      ? updateDto.getStartDate()
      : getSeriesBoundary(existingSeriesTrips, true);
  long seriesEnd = updateDto.getEndDate() != null
      ? updateDto.getEndDate()
      : getSeriesBoundary(existingSeriesTrips, false);

  List<Long> desiredOccurrences = buildSeriesOccurrenceEpochs(rootTrip, seriesStart, seriesEnd);
  if (desiredOccurrences.isEmpty()) {
    throw new RuntimeException("No trip dates generated for the provided range");
  }

  Map<LocalDate, Trip> existingByDate = new HashMap<>();
  for (Trip trip : existingSeriesTrips) {
    existingByDate.put(extractTripDate(trip), trip);
  }

  Trip templateSnapshot = cloneTripTemplate(rootTrip);
  Map<LocalDate, Trip> scheduledTrips = new LinkedHashMap<>();

  for (Long occurrenceEpoch : desiredOccurrences) {
    LocalDate occurrenceDate = epochToUtcDate(occurrenceEpoch);
    Trip scheduledTrip = existingByDate.remove(occurrenceDate);
    boolean isNewTrip = scheduledTrip == null;
    if (scheduledTrip == null) {
      scheduledTrip = new Trip();
    }

    syncTripFromTemplate(scheduledTrip, templateSnapshot, occurrenceEpoch, updatedBy, isNewTrip);
    scheduledTrips.put(occurrenceDate, scheduledTrip);
  }

  Trip newRoot = scheduledTrips.values().iterator().next();
  newRoot.setParentTrip(null);
  newRoot.setIsDeleted(false);
  newRoot.setDeletedAt(null);
  newRoot.setDeletedBy(null);
  Trip savedRoot = repository.save(newRoot);
  tripRealtimePublisher.publishUpdated(savedRoot);
  tripMail.notifyTrip(savedRoot, TripMailService.Notice.UPDATED);

  for (Trip scheduledTrip : scheduledTrips.values()) {
    if (scheduledTrip == savedRoot) {
      continue;
    }
    scheduledTrip.setParentTrip(savedRoot);
    scheduledTrip.setIsDeleted(false);
    scheduledTrip.setDeletedAt(null);
    scheduledTrip.setDeletedBy(null);
    Trip savedScheduledTrip = repository.save(scheduledTrip);
    tripRealtimePublisher.publishUpdated(savedScheduledTrip);
    tripMail.notifyTrip(savedScheduledTrip, TripMailService.Notice.UPDATED);
  }

  for (Trip obsoleteTrip : existingByDate.values()) {
    softDeleteTrip(obsoleteTrip, updatedBy);
    Trip deletedTrip = repository.save(obsoleteTrip);
    tripRealtimePublisher.publishDeleted(deletedTrip);
    tripMail.notifyTrip(deletedTrip, TripMailService.Notice.CANCELLED);
  }

  return savedRoot;
}

private Tenant resolveTenant(String tenantId, String invalidMessage) {
  return tenantRepository.findById(UUID.fromString(tenantId))
      .orElseThrow(() -> new RuntimeException(invalidMessage));
}

private Tenant resolveOptionalTenant(String tenantId, String invalidMessage) {
  if (!hasText(tenantId)) {
    return null;
  }
  return resolveTenant(tenantId, invalidMessage);
}

private DutyType resolveDutyType(String dutyTypeId) {
  return dutyTypeRepository.findById(UUID.fromString(dutyTypeId))
      .orElseThrow(() -> new RuntimeException("Invalid duty type"));
}

private VehicleType resolveVehicleType(String vehicleTypeId) {
  return vehicleTypeRepository.findById(UUID.fromString(vehicleTypeId))
      .orElseThrow(() -> new RuntimeException("Invalid vehicle type"));
}

private void validateOwnerAssignment(Trip trip) {
  if (trip.getDriver() == null && trip.getVehicle() == null) return;
  UUID vendor = trip.getVendor() == null ? null : trip.getVendor().getId();
  UUID driver = trip.getDriver() == null ? null : trip.getDriver().getId();
  UUID vehicle = trip.getVehicle() == null ? null : trip.getVehicle().getId();
  for (var owner : repository.lockAssignmentOwners(vendor, driver, vehicle)) {
    if (!owner.isActive() || !owner.getTenant().getId().equals(vendor)
        || !owner.getDriver().getId().equals(driver) || !owner.getVehicle().getId().equals(vehicle)) {
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
          "Assign the active owner-cum-driver and owned vehicle together under their vendor");
    }
  }
}

private Driver resolveOptionalDriver(String driverId) {
  if (!hasText(driverId)) {
    return null;
  }
  return driverRepository.findById(UUID.fromString(driverId))
      .orElseThrow(() -> new RuntimeException("Invalid driver"));
}

private Vehicle resolveOptionalVehicle(String vehicleId) {
  if (!hasText(vehicleId)) {
    return null;
  }
  return vehicleRepository.findById(UUID.fromString(vehicleId))
      .orElseThrow(() -> new RuntimeException("Invalid vehicle"));
}

private PeopleTenant resolveOptionalPeople(String peopleId, String invalidMessage) {
  if (!hasText(peopleId)) {
    return null;
  }

  PeopleTenant person = peopleTenantRepository.findById(UUID.fromString(peopleId))
      .orElseThrow(() -> new RuntimeException(invalidMessage));

  if (person.getName() == null) {
    throw new RuntimeException(invalidMessage);
  }

  return person;
}

private Trip resolveParentTrip(String parentTripId, UUID tripId) {
  if (!hasText(parentTripId)) {
    return null;
  }

  UUID parentId = UUID.fromString(parentTripId);
  if (parentId.equals(tripId)) {
    throw new RuntimeException("Trip cannot be its own parent");
  }

  return repository.findById(parentId)
      .orElseThrow(() -> new RuntimeException("Invalid parent trip"));
}

private List<PeopleTenant> resolvePassengers(List<String> passengerIds) {
  if (passengerIds == null || passengerIds.isEmpty()) {
    return new ArrayList<>();
  }

  List<UUID> ids = passengerIds.stream()
      .map(UUID::fromString)
      .toList();

  List<PeopleTenant> people = peopleTenantRepository.findAllById(ids);
  if (people.size() != ids.size()) {
    throw new RuntimeException("One or more passengers not found");
  }

  people.forEach(p -> {
    if (p.getName() == null) {
      throw new RuntimeException("Passenger name cannot be null: " + p.getId());
    }
  });

  return new ArrayList<>(people);
}

private void validateAssociateCustomerPeople(
    List<PeopleTenant> people,
    VendorPartner associateCustomerLink,
    String fieldName
) {
  UUID expectedPartnerId = associateCustomerLink.getId();
  for (PeopleTenant person : people) {
    VendorPartner ownerLink = person.getOwnerVendorPartner();
    if (ownerLink == null || !expectedPartnerId.equals(ownerLink.getId())) {
      throw new RuntimeException("Selected " + fieldName + " must be saved under the selected associate customer");
    }
  }
}

private void replaceStops(Trip trip, List<TripStopRequestDTO> stopDtos, List<PeopleTenant> passengers) {
  trip.getStops().clear();

  if (stopDtos == null || stopDtos.isEmpty()) {
    return;
  }

  for (TripStopRequestDTO stopDto : stopDtos) {
    if (stopDto.getAddressText() == null) {
      throw new RuntimeException("Stop addressText cannot be null");
    }

    TripStop stop = buildTripStop(stopDto, trip, passengers);
    trip.getStops().add(stop);
  }
}

private TripStop buildTripStop(TripStopRequestDTO dto, Trip trip, List<PeopleTenant> passengers) {
  TripStop stop = new TripStop();
  stop.setTrip(trip);
  stop.setSequenceNumber(dto.getSequenceNumber());
  stop.setStopType(dto.getStopType());
  stop.setAddressText(dto.getAddressText());
  stop.setFormattedAddress(dto.getFormattedAddress());
  stop.setLatitude(dto.getLatitude());
  stop.setLongitude(dto.getLongitude());
  stop.setPassengers(new ArrayList<>());
  if (dto.getPassengers() == null) return stop;
  if (!dto.getPassengers().isEmpty() && dto.getStopType() != TripStop.StopType.PICKUP) {
    throw new RuntimeException("Passenger pickup assignments are only allowed on PICKUP stops");
  }

  Set<UUID> validPassengerIds = passengers.stream().map(PeopleTenant::getId)
      .collect(java.util.stream.Collectors.toSet());
  Set<UUID> stopPassengerIds = new HashSet<>();
  for (TripStopPassengerRequestDTO passengerDto : dto.getPassengers()) {
    UUID passengerId = UUID.fromString(passengerDto.getPassengerId());
    if (!validPassengerIds.contains(passengerId)) {
      throw new RuntimeException("Stop passenger must be included in trip passengerIds: " + passengerId);
    }
    if (!stopPassengerIds.add(passengerId)) {
      throw new RuntimeException("Passenger cannot be listed more than once at the same stop: " + passengerId);
    }
    if (passengerDto.getPickupTime() == null) {
      throw new RuntimeException("Pickup time is required for each passenger assigned to a stop");
    }
    stop.getPassengers().add(new TripStopPassenger(passengerId, passengerDto.getPickupTime()));
  }
  return stop;
}

private void validatePickupStopAssignments(List<PeopleTenant> passengers, List<TripStop> stops) {
  Set<UUID> expectedIds = passengers.stream().map(PeopleTenant::getId)
      .collect(java.util.stream.Collectors.toSet());
  Set<UUID> assignedIds = new HashSet<>();
  for (TripStop stop : stops) {
    if (stop.getStopType() != TripStop.StopType.PICKUP) continue;
    if (stop.getPassengers() == null || stop.getPassengers().isEmpty()) {
      throw new RuntimeException("Every pickup stop must list its passengers and pickup times");
    }
    for (TripStopPassenger passenger : stop.getPassengers()) {
      if (!expectedIds.contains(passenger.getPassengerId())) {
        throw new RuntimeException("Pickup stop passenger must be included in trip passengerIds");
      }
      if (!assignedIds.add(passenger.getPassengerId())) {
        throw new RuntimeException("Each passenger must have exactly one pickup stop");
      }
    }
  }
  if (!assignedIds.equals(expectedIds)) {
    throw new RuntimeException("Each passenger must be assigned to a pickup stop with a pickupTime");
  }
}

private void replacePassengerCustomFieldValues(
    Trip trip,
    List<PeopleTenant> passengers,
    List<TripPassengerCustomFieldValueRequestDTO> valueDtos
) {
  trip.getPassengerCustomFieldValues().clear();

  if (valueDtos == null || valueDtos.isEmpty()) {
    return;
  }

  if (passengers == null || passengers.isEmpty()) {
    throw new RuntimeException("passengerIds are required when passengerCustomFieldValues are provided");
  }
  VendorPartner associateCustomerLink = trip.getClientVendor() == null ? null
      : tripBillingService.resolveAssociateCustomerPartner(trip.getTenant(), trip.getClientVendor().getId());

  Set<UUID> validPassengerIds = passengers.stream()
      .map(PeopleTenant::getId)
      .collect(java.util.stream.Collectors.toSet());
  Set<String> payloadDuplicateGuard = new HashSet<>();

  for (TripPassengerCustomFieldValueRequestDTO item : valueDtos) {
    UUID passengerId = UUID.fromString(item.getPassengerId());
    UUID customFieldId = UUID.fromString(item.getCustomFieldId());

    if (!validPassengerIds.contains(passengerId)) {
      throw new RuntimeException("Custom-field value passenger must be present in passengerIds");
    }

    String uniqueKey = passengerId + "::" + customFieldId;
    if (!payloadDuplicateGuard.add(uniqueKey)) {
      throw new RuntimeException("Duplicate custom field provided for same passenger");
    }

    PeopleTenant passenger = passengers.stream()
        .filter(p -> passengerId.equals(p.getId()))
        .findFirst()
        .orElseThrow(() -> new RuntimeException("Invalid passenger in custom-field values"));

    Tenant tripClient = trip.getOrganisation() != null ? trip.getOrganisation() : trip.getClientVendor();
    if (tripClient == null) {
      throw new RuntimeException("Trip client is required for custom-field values");
    }
    CustomField customField = customFieldRepository
        .findByIdAndTenant_Id(customFieldId, tripClient.getId())
        .orElseThrow(() -> new RuntimeException("Invalid custom field for trip client"));
    validateCustomFieldScope(customField, trip.getTenant(), associateCustomerLink);

    TripPassengerCustomFieldValue valueRow = new TripPassengerCustomFieldValue();
    valueRow.setTrip(trip);
    valueRow.setPassenger(passenger);
    valueRow.setCustomField(customField);
    valueRow.setValue(item.getValue() == null ? null : item.getValue().trim());
    valueRow.setCreatedBy(trip.getCreatedBy());
    valueRow.setUpdatedBy(trip.getUpdatedBy());

    trip.getPassengerCustomFieldValues().add(valueRow);
  }
}

private void validateCustomFieldScope(CustomField customField, Tenant actingVendor, VendorPartner associateCustomerLink) {
  if (associateCustomerLink != null) {
    if (customField.getOwnerVendorPartner() == null
        || !associateCustomerLink.getId().equals(customField.getOwnerVendorPartner().getId())
        || customField.getCreatedByVendor() == null
        || !actingVendor.getId().equals(customField.getCreatedByVendor().getId())) {
      throw new RuntimeException("Custom field is not available in this associate-customer context");
    }
    return;
  }

  if (customField.getOwnerVendorPartner() != null
      || (customField.getCreatedByVendor() != null
          && !actingVendor.getId().equals(customField.getCreatedByVendor().getId()))) {
    throw new RuntimeException("Custom field is not available to this vendor");
  }
}

private boolean hasText(String value) {
  return value != null && !value.isBlank();
}

private String normalizeCity(String city) {
  return city == null || city.isBlank() ? null : city.trim();
}

private Long parseLongValue(Object value) {
  if (value == null) {
    return null;
  }
  if (value instanceof Long longValue) {
    return longValue;
  }
  try {
    return Long.parseLong(value.toString());
  } catch (Exception ex) {
    return null;
  }
}

private boolean isParentSeriesTrip(Trip trip) {
  return trip != null
      && trip.getParentTrip() == null
      && (trip.getTripType() == Trip.TripType.MULTI_DAY || trip.getTripType() == Trip.TripType.RECURRING);
}

private List<Trip> getActiveSeriesTrips(UUID tenantId, UUID rootTripId) {
  List<Trip> seriesTrips = repository.findAll((root, query, cb) -> {
    query.distinct(true);

    var rootPredicate = cb.equal(root.get("id"), rootTripId);
    var childPredicate = cb.equal(root.join("parentTrip", JoinType.LEFT).get("id"), rootTripId);
    var notDeletedPredicate = cb.equal(root.get("isDeleted"), false);

    if (tenantId == null) {
      return cb.and(notDeletedPredicate, cb.or(rootPredicate, childPredicate));
    }

    List<Predicate> tenantVisibilityPredicates = new ArrayList<>();
    try {
      tenantVisibilityPredicates.add(cb.equal(root.join("tenant", JoinType.LEFT).get("id"), tenantId));
    } catch (Exception ignored) {}
    try {
      tenantVisibilityPredicates.add(cb.equal(root.join("organisation", JoinType.LEFT).get("id"), tenantId));
    } catch (Exception ignored) {}
    try {
      tenantVisibilityPredicates.add(cb.equal(root.join("vendor", JoinType.LEFT).get("id"), tenantId));
    } catch (Exception ignored) {}
    try {
      tenantVisibilityPredicates.add(cb.equal(root.join("assignedByVendor", JoinType.LEFT).get("id"), tenantId));
    } catch (Exception ignored) {}
    try {
      tenantVisibilityPredicates.add(cb.equal(root.join("previousVendor", JoinType.LEFT).get("id"), tenantId));
    } catch (Exception ignored) {}
    try {
      tenantVisibilityPredicates.add(cb.equal(root.join("clientVendor", JoinType.LEFT).get("id"), tenantId));
    } catch (Exception ignored) {}

    if (!tenantVisibilityPredicates.isEmpty()) {
      return cb.and(cb.or(tenantVisibilityPredicates.toArray(new Predicate[0])), notDeletedPredicate, cb.or(rootPredicate, childPredicate));
    }

    return cb.and(notDeletedPredicate, cb.or(rootPredicate, childPredicate));
  }, Pageable.unpaged()).getContent();

  seriesTrips.sort(Comparator.comparing(trip -> trip.getPickupTime() != null ? trip.getPickupTime() : Long.MAX_VALUE));
  return seriesTrips;
}

private long getSeriesBoundary(List<Trip> seriesTrips, boolean startBoundary) {
  var stream = seriesTrips.stream()
      .mapToLong(trip -> trip.getPickupTime() != null ? trip.getPickupTime() : trip.getStartDate());

  return (startBoundary ? stream.min() : stream.max())
      .orElseThrow(() -> new RuntimeException(startBoundary
          ? "Unable to determine current trip series start date"
          : "Unable to determine current trip series end date"));
}

private List<Long> buildSeriesOccurrenceEpochs(Trip templateTrip, long seriesStart, long seriesEnd) {
  if (templateTrip.getTripType() == Trip.TripType.MULTI_DAY) {
    return buildMultiDayOccurrenceEpochs(templateTrip, seriesStart, seriesEnd);
  }

  if (templateTrip.getTripType() == Trip.TripType.RECURRING) {
    return buildRecurringOccurrenceEpochs(templateTrip, seriesStart, seriesEnd);
  }

  return List.of(seriesStart);
}

private List<Long> buildMultiDayOccurrenceEpochs(Trip templateTrip, long seriesStart, long seriesEnd) {
  LocalDate start = Instant.ofEpochSecond(seriesStart).atZone(ZoneOffset.UTC).toLocalDate();
  LocalDate end = Instant.ofEpochSecond(seriesEnd).atZone(ZoneOffset.UTC).toLocalDate();

  if (end.isBefore(start)) {
    throw new RuntimeException("endDate must be greater than or equal to startDate for MULTI_DAY trip");
  }

  List<Long> occurrences = new ArrayList<>();
  LocalDate cursor = start;
  while (!cursor.isAfter(end)) {
    occurrences.add(buildTripDateTimeEpoch(cursor, templateTrip.getPickupTime()));
    cursor = cursor.plusDays(1);
  }
  return occurrences;
}

private List<Long> buildRecurringOccurrenceEpochs(Trip templateTrip, long seriesStart, long seriesEnd) {
  if (templateTrip.getRecurrenceFrequency() == null) {
    throw new RuntimeException("recurrenceFrequency is required for RECURRING trip");
  }
  if (templateTrip.getRecurrenceInterval() == null || templateTrip.getRecurrenceInterval() < 1) {
    throw new RuntimeException("recurrenceInterval must be at least 1 for RECURRING trip");
  }

  LocalDate start = Instant.ofEpochSecond(seriesStart).atZone(ZoneOffset.UTC).toLocalDate();
  LocalDate end = Instant.ofEpochSecond(seriesEnd).atZone(ZoneOffset.UTC).toLocalDate();

  if (end.isBefore(start)) {
    throw new RuntimeException("endDate must be greater than or equal to startDate for RECURRING trip");
  }

  List<Long> occurrences = new ArrayList<>();

  if (templateTrip.getRecurrenceFrequency() == Trip.RecurrenceFrequency.MONTHLY) {
    LocalDate cursor = start;
    while (!cursor.isAfter(end)) {
      occurrences.add(buildTripDateTimeEpoch(cursor, templateTrip.getPickupTime()));
      cursor = cursor.plusMonths(templateTrip.getRecurrenceInterval());
    }
    return occurrences;
  }

  Set<DayOfWeekValue> allowedDays = parseAllowedDays(templateTrip.getDaysOfWeek(), templateTrip.getRecurrenceFrequency());
  LocalDate cursor = start;
  while (!cursor.isAfter(end)) {
    long weeksFromStart = ChronoUnit.WEEKS.between(start, cursor);
    boolean matchesInterval = weeksFromStart % templateTrip.getRecurrenceInterval() == 0;

    if (matchesInterval && allowedDays.contains(DayOfWeekValue.from(cursor.getDayOfWeek()))) {
      occurrences.add(buildTripDateTimeEpoch(cursor, templateTrip.getPickupTime()));
    }

    cursor = cursor.plusDays(1);
  }

  return occurrences;
}

private void syncTripFromTemplate(Trip target, Trip template, long occurrenceEpoch, UUID updatedBy, boolean isNewTrip) {
  target.setTripCode(template.getTripCode());
  target.setTripType(template.getTripType());
  target.setTripCategory(template.getTripCategory());
  target.setRecurrenceInterval(template.getRecurrenceInterval());
  target.setDaysOfWeek(template.getDaysOfWeek());
  target.setRecurrenceFrequency(template.getRecurrenceFrequency());
  target.setOrganisation(template.getOrganisation());
  target.setTenant(template.getTenant());
  target.setVendor(template.getVendor());
  target.setClientVendor(template.getClientVendor());
  target.setAssignedByVendor(template.getAssignedByVendor());
  target.setIsShareToPartner(template.getIsShareToPartner());
  target.setPartnerResponseStatus(template.getPartnerResponseStatus());
  target.setPreviousVendor(template.getPreviousVendor());
  target.setNotes(template.getNotes());
  target.setDriver(template.getDriver());
  target.setVehicle(template.getVehicle());
  if (template.getSupplierVehicle() != null) target.assignSupplierVehicle(template.getSupplierVehicle());
  target.setDispatchCenter(template.getDispatchCenter());
  target.setDutyType(template.getDutyType());
  target.setVehicleType(template.getVehicleType());
  target.setCity(template.getCity());
  target.setAirportTransferType(template.getAirportTransferType());
  target.setBooker(template.getBooker());
  target.setPassengers(template.getPassengers() == null ? new ArrayList<>() : new ArrayList<>(template.getPassengers()));
  target.setPickupTime(occurrenceEpoch);
  target.setStartDate(occurrenceEpoch);
  target.setEndDate(occurrenceEpoch);
  target.setUpdatedBy(updatedBy != null ? updatedBy.toString() : template.getUpdatedBy());

  if (isNewTrip) {
    target.setCreatedBy(updatedBy != null ? updatedBy.toString() : template.getCreatedBy());
    target.setTripStatus(Trip.TripStatus.CREATED);
    target.setStartOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
    target.setEndOtp((long) ThreadLocalRandom.current().nextInt(1000, 10000));
  }

  copyStopsFromTemplate(target, template);
  copyPassengerCustomFieldValuesFromTemplate(target, template);
}

private void copyStopsFromTemplate(Trip target, Trip template) {
  target.getStops().clear();

  if (template.getStops() == null || template.getStops().isEmpty()) {
    return;
  }

  for (TripStop stop : template.getStops()) {
    TripStop copiedStop = new TripStop();
    copiedStop.setSequenceNumber(stop.getSequenceNumber());
    copiedStop.setStopType(stop.getStopType());
    copiedStop.setAddressText(stop.getAddressText());
    copiedStop.setFormattedAddress(stop.getFormattedAddress());
    copiedStop.setLatitude(stop.getLatitude());
    copiedStop.setLongitude(stop.getLongitude());
    copiedStop.setAccurate(stop.getAccurate());
    copiedStop.setPassengers(stop.getPassengers() == null ? new ArrayList<>() : stop.getPassengers().stream()
        .map(passenger -> new TripStopPassenger(passenger.getPassengerId(), passenger.getPickupTime()))
        .collect(java.util.stream.Collectors.toCollection(ArrayList::new)));
    copiedStop.setTrip(target);
    target.getStops().add(copiedStop);
  }
}

private void copyPassengerCustomFieldValuesFromTemplate(Trip target, Trip template) {
  target.getPassengerCustomFieldValues().clear();

  if (template.getPassengerCustomFieldValues() == null || template.getPassengerCustomFieldValues().isEmpty()) {
    return;
  }

  for (TripPassengerCustomFieldValue sourceValue : template.getPassengerCustomFieldValues()) {
    TripPassengerCustomFieldValue copiedValue = new TripPassengerCustomFieldValue();
    copiedValue.setTrip(target);
    copiedValue.setPassenger(sourceValue.getPassenger());
    copiedValue.setCustomField(sourceValue.getCustomField());
    copiedValue.setValue(sourceValue.getValue());
    copiedValue.setCreatedBy(sourceValue.getCreatedBy());
    copiedValue.setUpdatedBy(target.getUpdatedBy());
    target.getPassengerCustomFieldValues().add(copiedValue);
  }
}

private void softDeleteTrip(Trip trip, UUID deletedBy) {
  trip.setIsDeleted(true);
  trip.setDeletedAt(Instant.now().toEpochMilli());
  trip.setDeletedBy(deletedBy != null ? deletedBy.toString() : trip.getUpdatedBy());
}

private LocalDate extractTripDate(Trip trip) {
  Long epoch = trip.getPickupTime() != null ? trip.getPickupTime() : trip.getStartDate();
  if (epoch == null) {
    throw new RuntimeException("Trip date is missing for trip: " + trip.getId());
  }
  return epochToUtcDate(epoch);
}

private LocalDate epochToUtcDate(long epochSeconds) {
  return Instant.ofEpochSecond(epochSeconds)
      .atZone(ZoneOffset.UTC)
      .toLocalDate();
}

private Trip cloneTripTemplate(Trip source) {
  Trip clone = new Trip();
  clone.setTripCode(source.getTripCode());
  clone.setTripType(source.getTripType());
  clone.setTripCategory(source.getTripCategory());
  clone.setRecurrenceInterval(source.getRecurrenceInterval());
  clone.setDaysOfWeek(source.getDaysOfWeek());
  clone.setRecurrenceFrequency(source.getRecurrenceFrequency());
  clone.setOrganisation(source.getOrganisation());
  clone.setTenant(source.getTenant());
  clone.setVendor(source.getVendor());
  clone.setClientVendor(source.getClientVendor());
  clone.setAssignedByVendor(source.getAssignedByVendor());
  clone.setIsShareToPartner(source.getIsShareToPartner());
  clone.setPartnerResponseStatus(source.getPartnerResponseStatus());
  clone.setPreviousVendor(source.getPreviousVendor());
  clone.setNotes(source.getNotes());
  clone.setDriver(source.getDriver());
  clone.setVehicle(source.getVehicle());
  if (source.getSupplierVehicle() != null) clone.assignSupplierVehicle(source.getSupplierVehicle());
  clone.setDispatchCenter(source.getDispatchCenter());
  clone.setDutyType(source.getDutyType());
  clone.setVehicleType(source.getVehicleType());
  clone.setCity(source.getCity());
  clone.setAirportTransferType(source.getAirportTransferType());
  clone.setPassengers(source.getPassengers() == null ? null : new ArrayList<>(source.getPassengers()));
  clone.setPassengerCustomFieldValues(new ArrayList<>());
  if (source.getPassengerCustomFieldValues() != null) {
    for (TripPassengerCustomFieldValue sourceValue : source.getPassengerCustomFieldValues()) {
      TripPassengerCustomFieldValue copiedValue = new TripPassengerCustomFieldValue();
      copiedValue.setTrip(clone);
      copiedValue.setPassenger(sourceValue.getPassenger());
      copiedValue.setCustomField(sourceValue.getCustomField());
      copiedValue.setValue(sourceValue.getValue());
      copiedValue.setCreatedBy(sourceValue.getCreatedBy());
      clone.getPassengerCustomFieldValues().add(copiedValue);
    }
  }
  clone.setBooker(source.getBooker());
  clone.setPickupTime(source.getPickupTime());
  clone.setStartDate(source.getStartDate());
  clone.setEndDate(source.getEndDate());
  clone.setIsManualTrip(source.getIsManualTrip());
  clone.setCreatedBy(source.getCreatedBy());
  clone.setTripStatus(Trip.TripStatus.CREATED);

  clone.setStops(new ArrayList<>());
  if (source.getStops() != null) {
    for (TripStop stop : source.getStops()) {
      TripStop copiedStop = new TripStop();
      copiedStop.setSequenceNumber(stop.getSequenceNumber());
      copiedStop.setStopType(stop.getStopType());
      copiedStop.setAddressText(stop.getAddressText());
      copiedStop.setFormattedAddress(stop.getFormattedAddress());
      copiedStop.setLatitude(stop.getLatitude());
      copiedStop.setLongitude(stop.getLongitude());
      copiedStop.setAccurate(stop.getAccurate());
      copiedStop.setTrip(clone);
      clone.getStops().add(copiedStop);
    }
  }

  return clone;
}

private void applyAirportTransferType(Trip trip, DutyType dutyType, TypeAirportTransfer airportTransferType) {
  if (trip == null) {
    return;
  }

  if (dutyType == null || dutyType.getTypeOfDuty() != DutyType.typeDuty.AIRPORT_TRANSFER_FIXED) {
    trip.setAirportTransferType(null);
    return;
  }

  if (airportTransferType == null) {
    return;
  }

  trip.setAirportTransferType(airportTransferType);
}

private long buildTripDateTimeEpoch(LocalDate date, Long pickupTime) {
  LocalTime parsedPickupTime = parsePickupTime(pickupTime);
  return date.atTime(parsedPickupTime).toEpochSecond(ZoneOffset.UTC);
}

private LocalTime parsePickupTime(Long pickupTime) {
  if (pickupTime == null || pickupTime <= 0) {
    return LocalTime.MIDNIGHT;
  }

  // pickupTime is stored as epoch seconds; take only the UTC time-of-day part.
  return Instant.ofEpochSecond(pickupTime)
      .atZone(ZoneOffset.UTC)
      .toLocalTime()
      .withSecond(0)
      .withNano(0);
}

private Set<DayOfWeekValue> parseAllowedDays(String daysOfWeek, Trip.RecurrenceFrequency frequency) {
  Set<DayOfWeekValue> allowedDays = new HashSet<>();

  if (daysOfWeek == null || daysOfWeek.isBlank()) {
    if (frequency == Trip.RecurrenceFrequency.WEEKLY) {
      throw new RuntimeException("daysOfWeek is required for WEEKLY recurring trip");
    }
    return allowedDays;
  }

  if (frequency != Trip.RecurrenceFrequency.WEEKLY) {
    return allowedDays;
  }

  Arrays.stream(daysOfWeek.split(","))
      .map(String::trim)
      .filter(value -> !value.isBlank())
      .map(DayOfWeekValue::from)
      .forEach(allowedDays::add);

  return allowedDays;
}

private enum DayOfWeekValue {
  MON, TUE, WED, THU, FRI, SAT, SUN;

  static DayOfWeekValue from(String value) {
    return DayOfWeekValue.valueOf(value.trim().substring(0, 3).toUpperCase(Locale.ROOT));
  }

  static DayOfWeekValue from(DayOfWeek value) {
    return DayOfWeekValue.valueOf(value.name().substring(0, 3).toUpperCase(Locale.ROOT));
  }
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip dispatchTrip(UUID tokenTenantId, Tenant tokenTenant, UserAccount user, UUID tripID, TripDispatchRequestDTO dispatchData) {
  Trip trip = findTripForTenant(tokenTenantId, tripID);
  authorizeTripLifecycleAction(trip, tokenTenantId, tokenTenant, user, false);
  ensureTripStatus(trip, Trip.TripStatus.CREATED, Trip.TripStatus.CONFIRMED, Trip.TripStatus.ALLOTTED, Trip.TripStatus.DRIVER_ACCEPTED, Trip.TripStatus.REALLOCATED);

  TripSummary summary = getOrCreateTripSummary(trip);
  summary.setDispatchLat(dispatchData.getDispatchLat());
  summary.setDispatchLng(dispatchData.getDispatchLng());
  summary.setGarageStartTime(resolveLifecycleTime(trip, dispatchData.getGarageStartTime(), "garageStartTime"));
  tripSummaryRepository.save(summary);

  // Older trips may lack one of the codes normally generated at booking.
  if (trip.getStartOtp() == null || trip.getEndOtp() == null) {
    var random = new java.security.SecureRandom();
    if (trip.getStartOtp() == null) trip.setStartOtp(random.nextLong(1000, 10000));
    if (trip.getEndOtp() == null) trip.setEndOtp(random.nextLong(1000, 10000));
  }
  trip.setTripStatus(Trip.TripStatus.DISPATCHED);
  syncCurrentDelegationStatus(trip);
  Trip savedTrip = repository.save(trip);
  tripAttentionService.clearResolvedReasons(savedTrip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  tripMail.sendDispatchOtps(savedTrip);
  return savedTrip;
}

@Override
@Transactional(readOnly = true)
public TripSummary findTripSummaryByIdResource(UUID tenantId, UUID tripSummaryId) {
  TripSummary summary = tripSummaryRepository.findById(tripSummaryId)
      .filter(item -> !Boolean.TRUE.equals(item.getIsDeleted()))
      .orElse(null);
  if (summary == null) {
    return null;
  }

  if (summary.getTripId() == null || !isTripVisibleToTenant(summary.getTripId(), tenantId)) {
    throw new RuntimeException("ACCESS DENIED: Trip summary is not accessible for this tenant");
  }
  return summary;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip arrivedTrip(UUID tokenTenantId, Tenant tokenTenant, UserAccount user, UUID tripID, TripArrivedRequestDTO arrivedData) {
  Trip trip = findTripForTenant(tokenTenantId, tripID);
  authorizeTripLifecycleAction(trip, tokenTenantId, tokenTenant, user, false);
  ensureTripStatus(trip, Trip.TripStatus.DISPATCHED, Trip.TripStatus.STARTED);

  TripSummary summary = getOrCreateTripSummary(trip);
  summary.setArrivedLat(arrivedData.getArrivedLat());
  summary.setArrivedLng(arrivedData.getArrivedLng());
  summary.setTripArrivedTime(resolveLifecycleTime(trip, arrivedData.getTripArrivedTime(), "tripArrivedTime"));
  tripSummaryRepository.save(summary);

  trip.setTripStatus(Trip.TripStatus.ARRIVED);
  syncCurrentDelegationStatus(trip);
  Trip savedTrip = repository.save(trip);
  tripAttentionService.clearResolvedReasons(savedTrip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  return savedTrip;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip startTrip(UUID tokenTenantId, Tenant tokenTenant, UserAccount user, UUID tripID, TripStartRequestDTO startData) {
  Trip trip = findTripForTenant(tokenTenantId, tripID);
  authorizeTripLifecycleAction(trip, tokenTenantId, tokenTenant, user, false);
  ensureTripStatus(trip, Trip.TripStatus.ARRIVED, Trip.TripStatus.DISPATCHED);

  if (trip.getStartOtp() == null || !trip.getStartOtp().equals(startData.getStartOtp())) {
    throw new RuntimeException("Invalid start OTP");
  }

  TripSummary summary = getOrCreateTripSummary(trip);
  summary.setTripStartKmOdo(startData.getTripStartKmOdo());
  summary.setTripStartLat(startData.getTripStartLat());
  summary.setTripStartLng(startData.getTripStartLng());
  summary.setTripStartTime(resolveLifecycleTime(trip, startData.getTripStartTime(), "tripStartTime"));
  tripSummaryRepository.save(summary);

  trip.setTripStatus(Trip.TripStatus.STARTED);
  syncCurrentDelegationStatus(trip);
  Trip savedTrip = repository.save(trip);
  tripAttentionService.clearResolvedReasons(savedTrip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  tripMail.notifyTrip(savedTrip, TripMailService.Notice.STARTED);
  return savedTrip;
}

@Override
@Transactional(rollbackFor = Exception.class)
public Trip dropTrip(UUID tokenTenantId, Tenant tokenTenant, UserAccount user, UUID tripID, TripDropRequestDTO dropData) {
  Trip trip = findTripForTenant(tokenTenantId, tripID);
  authorizeTripLifecycleAction(trip, tokenTenantId, tokenTenant, user, true);
  ensureTripStatus(trip, Trip.TripStatus.STARTED, Trip.TripStatus.ARRIVED);

  if (trip.getEndOtp() == null || !trip.getEndOtp().equals(dropData.getEndOtp())) {
    throw new RuntimeException("Invalid end OTP");
  }

  TripSummary summary = getOrCreateTripSummary(trip);
  summary.setTripEndKmOdo(dropData.getTripEndKmOdo());
  summary.setTripEndLat(dropData.getTripEndLat());
  summary.setTripEndLng(dropData.getTripEndLng());
  summary.setTripEndTime(resolveLifecycleTime(trip, dropData.getTripEndTime(), "tripEndTime"));
  summary.setGarageEndLat(dropData.getTripEndLat());
  summary.setGarageEndLng(dropData.getTripEndLng());
  summary.setGarageEndTime(resolveLifecycleTime(trip, dropData.getGarageEndTime(), "garageEndTime"));
  Long gpsDistanceMeters = calculateTripGPSDistance(trip.getId(), summary);
  summary.setTripGPSDistance(gpsDistanceMeters);
  summary.setTripRouteGpsKm(gpsDistanceMeters == null
      ? null
      : BigDecimal.valueOf(gpsDistanceMeters).divide(BigDecimal.valueOf(1000), 2, RoundingMode.HALF_UP));
  calculateDutyExtras(trip, summary);
  tripSummaryRepository.save(summary);


  trip.setTripStatus(Trip.TripStatus.COMPLETED);
  syncCurrentDelegationStatus(trip);
  Trip completedTrip = repository.save(trip);
  tripAttentionService.clearResolvedReasons(completedTrip);
  
  processAfterTripCompletion(completedTrip);
  tripMail.notifyTrip(completedTrip, TripMailService.Notice.COMPLETED);
  tripMail.notifyTrip(completedTrip, TripMailService.Notice.FEEDBACK);
  return completedTrip;
}

private Long calculateTripGPSDistance(UUID tripId, TripSummary summary) {
  Long startTime = summary.getTripStartTime();
  Long endTime = summary.getTripEndTime();
  if (startTime == null || endTime == null || endTime < startTime) {
    return null;
  }

  List<GeoCoordinate> points = new ArrayList<>();
  addCoordinate(points, summary.getTripStartLat(), summary.getTripStartLng());
  if (tripLocationUpdateRepository != null) {
    List<TripLocationUpdate> updates = tripLocationUpdateRepository
        .findByTrip_IdAndRecordedAtBetweenOrderByRecordedAtAscReceivedAtAsc(tripId, startTime, endTime);
    for (TripLocationUpdate update : updates) {
      addCoordinate(points, update.getLatitude(), update.getLongitude());
    }
  }
  addCoordinate(points, summary.getTripEndLat(), summary.getTripEndLng());

  if (points.size() < 2) {
    return null;
  }

  double distanceMeters = 0.0;
  for (int index = 1; index < points.size(); index++) {
    distanceMeters += distanceBetweenMeters(points.get(index - 1), points.get(index));
  }
  return Math.round(distanceMeters);
}

private void addCoordinate(List<GeoCoordinate> points, Double latitude, Double longitude) {
  if (latitude == null || longitude == null
      || latitude < -90.0 || latitude > 90.0
      || longitude < -180.0 || longitude > 180.0) {
    return;
  }
  GeoCoordinate next = new GeoCoordinate(latitude, longitude);
  if (!points.isEmpty()) {
    GeoCoordinate previous = points.get(points.size() - 1);
    if (Double.compare(previous.latitude(), next.latitude()) == 0
        && Double.compare(previous.longitude(), next.longitude()) == 0) {
      return;
    }
  }
  points.add(next);
}

private double distanceBetweenMeters(GeoCoordinate from, GeoCoordinate to) {
  final double earthRadiusMeters = 6_371_000.0;
  double latitudeDelta = Math.toRadians(to.latitude() - from.latitude());
  double longitudeDelta = Math.toRadians(to.longitude() - from.longitude());
  double a = Math.sin(latitudeDelta / 2.0) * Math.sin(latitudeDelta / 2.0)
      + Math.cos(Math.toRadians(from.latitude())) * Math.cos(Math.toRadians(to.latitude()))
      * Math.sin(longitudeDelta / 2.0) * Math.sin(longitudeDelta / 2.0);
  return earthRadiusMeters * 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
}

private record GeoCoordinate(double latitude, double longitude) {}

@Transactional(rollbackFor = Exception.class)
public Trip executeManualTrip(
    UUID tokenTenantId,
    Tenant tokenTenant,
    UserAccount user,
    UUID tripId,
    ManualTripExecuteRequestDTO executeData
) {
  Trip trip = findTripForTenant(tokenTenantId, tripId);
  if (!Boolean.TRUE.equals(trip.getIsManualTrip())) {
    throw new RuntimeException("This endpoint can only execute manual trips");
  }
  if (executeData == null || executeData.getDispatchData() == null || executeData.getArrivedData() == null
      || executeData.getStartData() == null || executeData.getDropData() == null) {
    throw new RuntimeException("dispatchData, arrivedData, startData, and dropData are required");
  }
  if (executeData.getTripRouteUrl() == null || executeData.getTripRouteUrl().isBlank()) {
    throw new RuntimeException("tripRouteUrl is required and must contain a Base64 encoded image");
  }

  // Manual close is also the recovery path when the driver app has already
  // advanced the trip. Continue from its current lifecycle state instead of
  // replaying dispatch and failing the status guard.
  Trip.TripStatus currentStatus = trip.getTripStatus();
  if (currentStatus == Trip.TripStatus.CREATED
      || currentStatus == Trip.TripStatus.CONFIRMED
      || currentStatus == Trip.TripStatus.ALLOTTED
      || currentStatus == Trip.TripStatus.DRIVER_ACCEPTED
      || currentStatus == Trip.TripStatus.REALLOCATED) {
    dispatchTrip(tokenTenantId, tokenTenant, user, tripId, executeData.getDispatchData());
    currentStatus = Trip.TripStatus.DISPATCHED;
  }
  if (currentStatus == Trip.TripStatus.DISPATCHED) {
    arrivedTrip(tokenTenantId, tokenTenant, user, tripId, executeData.getArrivedData());
    currentStatus = Trip.TripStatus.ARRIVED;
  }
  if (currentStatus == Trip.TripStatus.ARRIVED) {
    startTrip(tokenTenantId, tokenTenant, user, tripId, executeData.getStartData());
    currentStatus = Trip.TripStatus.STARTED;
  }
  if (currentStatus != Trip.TripStatus.STARTED) {
    throw new RuntimeException("Manual trip cannot be closed from status " + currentStatus);
  }
  Trip completedTrip = dropTrip(tokenTenantId, tokenTenant, user, tripId, executeData.getDropData());
  TripSummary summary = getOrCreateTripSummary(completedTrip);
  summary.setTripRouteUrl(bucketStorage.storeBase64("trip-routes", executeData.getTripRouteUrl()));
  tripSummaryRepository.save(summary);
  return completedTrip;
}

/**
 * Calculates billable extras from the odometer and elapsed trip time. Local duties
 * include both KM and hour limits; outstation and pickup/drop duties include KM only.
 */
private void calculateDutyExtras(Trip trip, TripSummary summary) {
  DutyType dutyType = trip.getDutyType();
  if (dutyType == null || dutyType.getTypeOfDuty() == null) {
    return;
  }

  boolean isLocalDuty = dutyType.getTypeOfDuty() == DutyType.typeDuty.LOCAL;
  boolean hasIncludedKm = isLocalDuty
      || dutyType.getTypeOfDuty() == DutyType.typeDuty.OUTSTATION
      || dutyType.getTypeOfDuty() == DutyType.typeDuty.PICKUP_DROP;

  if (!hasIncludedKm) {
    return;
  }

  long odometerDistance = 0L;
  if (summary.getTripStartKmOdo() != null && summary.getTripEndKmOdo() != null) {
    odometerDistance = summary.getTripEndKmOdo() - summary.getTripStartKmOdo();
    if (odometerDistance < 0) {
      throw new RuntimeException("Trip end odometer cannot be less than trip start odometer");
    }
  }

  VendorOrganisation vendorOrganisation = findVendorOrganisation(trip);
  long allowedGarageKm = calculateAllowedGarageKm(summary, vendorOrganisation);
  long tripDistance = odometerDistance + allowedGarageKm;
  summary.setTripDistance(tripDistance);

  long includedKm = dutyType.getKm() == null ? 0L : dutyType.getKm().longValue();
  if (dutyType.getTypeOfDuty() == DutyType.typeDuty.OUTSTATION) {
    includedKm *= calculateOutstationDays(summary);
  }
  long extraKm = Math.max(0L, tripDistance - includedKm);
  summary.setTripExtraKmOdo(extraKm);
  summary.setTripExtraKm(extraKm);

  if (!isLocalDuty) {
    // Outstation packages are kilometre-and-day based; they do not have extra-hour charges.
    summary.setTripExtraHr(0L);
    return;
  }

  long tripDurationMillis = 0L;
  if (summary.getTripStartTime() != null && summary.getTripEndTime() != null) {
    tripDurationMillis = summary.getTripEndTime() - summary.getTripStartTime();
    if (tripDurationMillis < 0) {
      throw new RuntimeException("Trip end time cannot be before trip start time");
    }
  }

  tripDurationMillis += calculateAllowedGarageDurationMillis(summary, vendorOrganisation);
  summary.setTripDuration(tripDurationMillis);

  long includedDurationMillis = dutyType.getHr() == null
      ? 0L
      : dutyType.getHr().longValue() * 60L * 60L * 1000L;
  long extraDurationMillis = Math.max(0L, tripDurationMillis - includedDurationMillis);
  long extraHours = extraDurationMillis == 0L
      ? 0L
      : (extraDurationMillis + (60L * 60L * 1000L) - 1L) / (60L * 60L * 1000L);
  summary.setTripExtraHr(extraHours);
}

private long calculateOutstationDays(TripSummary summary) {
  if (summary.getTripStartTime() == null || summary.getTripEndTime() == null
      || summary.getTripEndTime() < summary.getTripStartTime()) {
    return 1L;
  }

  ZoneId zoneId = ZoneId.systemDefault();
  LocalDate startDate = Instant.ofEpochMilli(summary.getTripStartTime()).atZone(zoneId).toLocalDate();
  LocalDate endDate = Instant.ofEpochMilli(summary.getTripEndTime()).atZone(zoneId).toLocalDate();
  return ChronoUnit.DAYS.between(startDate, endDate) + 1L;
}

private VendorOrganisation findVendorOrganisation(Trip trip) {
  if (trip.getVendor() == null || trip.getOrganisation() == null || trip.getOrganisation().getId() == null) {
    return null;
  }
  return vendorOrganisationRepository
      .findByVendorAndOrganisation_Id(trip.getVendor(), trip.getOrganisation().getId())
      .orElse(null);
}

private long calculateAllowedGarageKm(TripSummary summary, VendorOrganisation vendorOrganisation) {
  if (vendorOrganisation == null || vendorOrganisation.getMaxGtgKmLimit() == null
      || vendorOrganisation.getMaxGtgKmLimit() <= 0) {
    return 0L;
  }

  if (!validCoordinates(summary.getDispatchLat(), summary.getDispatchLng())
      || !validCoordinates(summary.getTripStartLat(), summary.getTripStartLng())) {
    return 0L;
  }

  long dispatchToPickupKm = (long) Math.ceil(haversineDistanceKm(
      summary.getDispatchLat(), summary.getDispatchLng(), summary.getTripStartLat(), summary.getTripStartLng()));
  return Math.min(dispatchToPickupKm, vendorOrganisation.getMaxGtgKmLimit().longValue());
}

private long calculateAllowedGarageDurationMillis(TripSummary summary, VendorOrganisation vendorOrganisation) {
  if (vendorOrganisation == null || vendorOrganisation.getMaxGtgHrLimit() == null
      || vendorOrganisation.getMaxGtgHrLimit() <= 0 || summary.getGarageStartTime() == null) {
    return 0L;
  }

  Long tripStartTime = summary.getTripStartTime();
  if (tripStartTime == null || tripStartTime <= summary.getGarageStartTime()) {
    return 0L;
  }

  long actualGarageDuration = tripStartTime - summary.getGarageStartTime();
  long maxAllowedDuration = vendorOrganisation.getMaxGtgHrLimit().longValue() * 60L * 60L * 1000L;
  return Math.min(actualGarageDuration, maxAllowedDuration);
}

private boolean validCoordinates(Double latitude, Double longitude) {
  return latitude != null && longitude != null
      && latitude >= -90D && latitude <= 90D
      && longitude >= -180D && longitude <= 180D;
}

private double haversineDistanceKm(double fromLat, double fromLng, double toLat, double toLng) {
  double latitudeDifference = Math.toRadians(toLat - fromLat);
  double longitudeDifference = Math.toRadians(toLng - fromLng);
  double latitudeStart = Math.toRadians(fromLat);
  double latitudeEnd = Math.toRadians(toLat);
  double haversine = Math.sin(latitudeDifference / 2D) * Math.sin(latitudeDifference / 2D)
      + Math.cos(latitudeStart) * Math.cos(latitudeEnd)
      * Math.sin(longitudeDifference / 2D) * Math.sin(longitudeDifference / 2D);
  return 2D * 6371.0088D * Math.asin(Math.sqrt(haversine));
}

public void processAfterTripCompletion(Trip completedTrip) {
  if (completedTrip == null || completedTrip.getId() == null) {
    return;
  }

  UUID tripId = completedTrip.getId();
  Runnable completionTask = () -> tripCompletionWorkflowService.runAfterTripCompletion(tripId);

  if (TransactionSynchronizationManager.isActualTransactionActive()) {
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override
      public void afterCommit() {
        completionTask.run();
      }
    });
    return;
  }

  completionTask.run();
}

private long resolveLifecycleTime(Trip trip, Long requestedTime, String fieldName) {
  if (!Boolean.TRUE.equals(trip.getIsManualTrip())) {
    return System.currentTimeMillis();
  }
  if (requestedTime == null || requestedTime <= 0) {
    throw new RuntimeException(fieldName + " is required for manual trips and must be an epoch timestamp");
  }
  return requestedTime;
}

@Transactional(rollbackFor = Exception.class)
public Trip dispatchTrip(UUID tokenTenantId, UUID tripID, Map<String, Object> dispatchData) {
  TripDispatchRequestDTO dto = new TripDispatchRequestDTO();
  dto.setDispatchLat(toDouble(dispatchData.get("dispatchLat")));
  dto.setDispatchLng(toDouble(dispatchData.get("dispatchLng")));
  dto.setGarageStartTime(toLong(dispatchData.get("garageStartTime")));
  return dispatchTrip(tokenTenantId, null, null, tripID, dto);
}

private List<Label> resolveTripLabels(UUID tenantId, List<String> labelIds) {
  if (labelIds == null || labelIds.isEmpty()) {
    return new ArrayList<>();
  }

  List<Label> labels = new ArrayList<>();
  for (String labelIdValue : labelIds) {
    if (labelIdValue == null || labelIdValue.isBlank()) {
      continue;
    }
    UUID labelId = UUID.fromString(labelIdValue);
    Label label = labelRepository.findByIdAndTenant_IdAndIsDeletedFalse(labelId, tenantId)
        .orElseThrow(() -> new RuntimeException("Invalid label: " + labelIdValue));
    labels.add(label);
  }

  if (labels.isEmpty()) {
    return new ArrayList<>();
  }

  return labels;
}

private Trip findTripForTenant(UUID tenantId, UUID tripId) {
  Trip trip = repository.findById(tripId).orElse(null);
  if (trip == null || Boolean.TRUE.equals(trip.getIsDeleted())) {
    throw new RuntimeException("Trip not found");
  }
  if (!isTripVisibleToTenant(trip, tenantId)) {
    throw new RuntimeException("ACCESS DENIED: Trip is not accessible for this tenant");
  }
  return trip;
}

private boolean isTripVisibleToTenant(Trip trip, UUID tenantId) {
  if (trip == null) {
    return false;
  }
  if (tenantId == null) {
    return true;
  }

  UUID contextTenantId = trip.getTenant() != null ? trip.getTenant().getId() : null;
  UUID vendorTenantId = trip.getVendor() != null ? trip.getVendor().getId() : null;
  UUID assignedByVendorTenantId = trip.getAssignedByVendor() != null ? trip.getAssignedByVendor().getId() : null;
  UUID previousVendorTenantId = trip.getPreviousVendor() != null ? trip.getPreviousVendor().getId() : null;
  UUID clientVendorTenantId = trip.getClientVendor() != null ? trip.getClientVendor().getId() : null;
    UUID organisationTenantId = trip.getOrganisation() != null ? trip.getOrganisation().getId() : null;

    return tenantId.equals(contextTenantId)
      || tenantId.equals(organisationTenantId)
      || tenantId.equals(vendorTenantId)
      || tenantId.equals(assignedByVendorTenantId)
      || tenantId.equals(clientVendorTenantId)
      || tenantId.equals(previousVendorTenantId);
}

private boolean isPartnerVendorRestrictedUpdate(Tenant tokenTenant, Trip trip) {
  if (tokenTenant == null || tokenTenant.getId() == null || trip == null) {
    return false;
  }
  if (tokenTenant.getTenantType() != Tenant.TenantType.VENDOR) {
    return false;
  }
  if (trip.getVendor() == null || trip.getVendor().getId() == null) {
    return false;
  }
  // Only the vendor receiving a delegated trip is a partner vendor. A vendor assigned
  // directly by the organisation must be able to update the trip details supplied in
  // the PUT payload.
  return tokenTenant.getId().equals(trip.getVendor().getId())
      && trip.getAssignedByVendor() != null;
}

private void ensureTripStatus(Trip trip, Trip.TripStatus... allowedStatuses) {
  if (trip == null) {
    throw new RuntimeException("Trip not found");
  }

  if (allowedStatuses == null || allowedStatuses.length == 0) {
    return;
  }

  for (Trip.TripStatus allowedStatus : allowedStatuses) {
    if (trip.getTripStatus() == allowedStatus) {
      return;
    }
  }

  throw new RuntimeException("Trip cannot transition from status " + trip.getTripStatus());
}

private void authorizeTripLifecycleAction(
    Trip trip,
    UUID tenantId,
    Tenant tokenTenant,
    UserAccount user,
    boolean closingManualTrip
) {
  if (trip == null) {
    throw new RuntimeException("Trip not found");
  }
  if (user == null) {
    throw new RuntimeException("Authenticated user not found");
  }

  if (Boolean.TRUE.equals(trip.getIsManualTrip())) {
    if (tokenTenant == null || tokenTenant.getTenantType() != Tenant.TenantType.VENDOR) {
      throw new RuntimeException("Only vendor users can update manual trips");
    }

    if (closingManualTrip && isDriverUser(user)) {
      throw new RuntimeException("Driver cannot close manual trip");
    }
    return;
  }

  if (tenantId == null) {
    throw new RuntimeException("Tenant not found in token");
  }
  if (trip.getDriver() == null) {
    throw new RuntimeException("Driver is not assigned to this trip");
  }

  Driver actorDriver = driverRepository.findByAccount_Id(user.getId())
      .orElseThrow(() -> new RuntimeException("Only driver can update non-manual trip"));

  if (!actorDriver.getId().equals(trip.getDriver().getId())) {
    throw new RuntimeException("Only assigned driver can update this trip");
  }

  driverTenantMappingRepository.findByDriver_IdAndTenant_Id(actorDriver.getId(), tenantId)
      .filter(mapping -> Boolean.TRUE.equals(mapping.getActive()))
      .orElseThrow(() -> new RuntimeException("Driver does not belong to this tenant"));
}

private boolean isDriverUser(UserAccount user) {
  if (user == null || user.getId() == null) {
    return false;
  }
  return driverRepository.findByAccount_Id(user.getId()).isPresent();
}

private String generateTripCode() {
  return uniqueCodeGeneratorService.generateUniqueNumericCode(8, repository::existsByTripCode);
}

private TripSummary getOrCreateTripSummary(Trip trip) {
  TripSummary linkedSummary = trip.getTripSummary();
  if (linkedSummary != null) {
    return linkedSummary;
  }

  TripSummary summary = tripSummaryRepository.findByTripId_Id(trip.getId())
      .map(existing -> {
        if (existing.getTenant() == null) {
          existing.setTenant(trip.getTenant());
        }
        return existing;
      })
      .orElseGet(() -> {
        TripSummary newsummary = new TripSummary();
        newsummary.setTripId(trip);
        newsummary.setTenant(trip.getTenant());
        return newsummary;
      });
  trip.setTripSummary(summary);
  return summary;
}

private Double toDouble(Object value) {
  if (value == null) {
    return null;
  }
  if (value instanceof Number number) {
    return number.doubleValue();
  }
  try {
    return Double.parseDouble(value.toString());
  } catch (Exception ex) {
    throw new RuntimeException("Invalid coordinate value: " + value);
  }
}

private Long toLong(Object value) {
  if (value == null) {
    return null;
  }
  if (value instanceof Number number) {
    return number.longValue();
  }
  try {
    return Long.parseLong(value.toString());
  } catch (NumberFormatException ex) {
    throw new RuntimeException("Invalid epoch timestamp: " + value);
  }
}

@Transactional(rollbackFor = Exception.class)
public Trip allotDriverVehicle(Tenant tokenTenant, UUID tokenTenantId, UserAccount user, UUID tripID,
    TripAllotRequestDTO allotData) {
    Trip trip = findTripForTenant(tokenTenantId, tripID);
    ensureTripStatus(trip, Trip.TripStatus.CREATED, Trip.TripStatus.CONFIRMED);
  
    Driver driver = resolveOptionalDriver(allotData.getDriverId());
    Vehicle vehicle = resolveOptionalVehicle(allotData.getVehicleId());
    DispatchCenter dispatchCenter = resolveOptionalDispatchCenter(allotData.getDispatchCenterId());

     trip.setDriver(driver);
     trip.setVehicle(vehicle);
     validateOwnerAssignment(trip);
     trip.setDispatchCenter(dispatchCenter);
     trip.setTripStatus(Trip.TripStatus.ALLOTTED);
     syncCurrentDelegationStatus(trip);
     Trip savedTrip = repository.save(trip);
     tripAttentionService.clearResolvedReasons(savedTrip);
     tripRealtimePublisher.publishUpdated(savedTrip);
     tripMail.notifyTrip(savedTrip, TripMailService.Notice.ASSIGNED);
     return savedTrip;

}

@Transactional(rollbackFor = Exception.class)
public Trip reallotDriverVehicle(Tenant tokenTenant, UUID tokenTenantId, UserAccount user, UUID tripID,
    TripAllotRequestDTO allotData) {
    Trip trip = findTripForTenant(tokenTenantId, tripID);
    ensureTripStatus(trip, Trip.TripStatus.CREATED, Trip.TripStatus.CONFIRMED,
        Trip.TripStatus.ALLOTTED, Trip.TripStatus.REALLOCATED, Trip.TripStatus.DRIVER_REJECTED);

    trip.setDriver(resolveOptionalDriver(allotData.getDriverId()));
    trip.setVehicle(resolveOptionalVehicle(allotData.getVehicleId()));
    validateOwnerAssignment(trip);
    trip.setDispatchCenter(resolveOptionalDispatchCenter(allotData.getDispatchCenterId()));
    trip.setTripStatus(Trip.TripStatus.ALLOTTED);
    syncCurrentDelegationStatus(trip);
    Trip savedTrip = repository.save(trip);
    tripAttentionService.clearResolvedReasons(savedTrip);
    tripRealtimePublisher.publishUpdated(savedTrip);
    tripMail.notifyTrip(savedTrip, TripMailService.Notice.ASSIGNED);
    return savedTrip;
}

@Transactional(rollbackFor = Exception.class)
public Trip clearTripAllotment(UUID tokenTenantId, UUID tripId, UUID updatedBy) {
    Trip trip = findTripForTenant(tokenTenantId, tripId);
    ensureTripStatus(trip, Trip.TripStatus.ALLOTTED, Trip.TripStatus.REALLOCATED,
        Trip.TripStatus.DRIVER_REJECTED);
    trip.setDriver(null);
    trip.setVehicle(null);
    trip.setDispatchCenter(null);
    trip.setTripStatus(Trip.TripStatus.CONFIRMED);
    syncCurrentDelegationStatus(trip);
    if (updatedBy != null) {
      trip.setUpdatedBy(updatedBy.toString());
    }
    Trip savedTrip = repository.save(trip);
    tripAttentionService.clearResolvedReasons(savedTrip);
    tripRealtimePublisher.publishUpdated(savedTrip);
    tripMail.notifyTrip(savedTrip, TripMailService.Notice.ASSIGNED);
    return savedTrip;
}

@Transactional(rollbackFor = Exception.class)
public Trip cancelTrip(UUID tokenTenantId, UUID tripId, UUID updatedBy) {
    Trip trip = findTripForTenant(tokenTenantId, tripId);
    ensureTripStatus(trip, Trip.TripStatus.CREATED, Trip.TripStatus.REQUESTING,
        Trip.TripStatus.CONFIRMED, Trip.TripStatus.ALLOTTED, Trip.TripStatus.REALLOCATED,
        Trip.TripStatus.DRIVER_ACCEPTED, Trip.TripStatus.DRIVER_REJECTED);
    trip.setTripStatus(Trip.TripStatus.CANCELLED);
    syncCurrentDelegationStatus(trip);
    if (updatedBy != null) {
      trip.setUpdatedBy(updatedBy.toString());
    }
    Trip savedTrip = repository.save(trip);
    tripAttentionService.clearResolvedReasons(savedTrip);
    tripRealtimePublisher.publishUpdated(savedTrip);
    tripMail.notifyTrip(savedTrip, TripMailService.Notice.CANCELLED);
    return savedTrip;
}

private DispatchCenter resolveOptionalDispatchCenter(String dispatchCenterId) {
  if (!hasText(dispatchCenterId)) {
    return null;
  }
  return dispatchCenterRepo.findById(UUID.fromString(dispatchCenterId))
      .orElseThrow(() -> new RuntimeException("Invalid dispatch center"));  
}

@Transactional(rollbackFor = Exception.class)
public Trip confirmTrip(Tenant tokenTenant, UUID tripId, UUID updatedBy){
  Trip trip = findTripForTenant(tokenTenant.getId(), tripId);
  if (trip.getTripStatus() == Trip.TripStatus.CONFIRMED) return trip;
  
  trip.setUpdatedBy(updatedBy.toString());
  trip.setTripStatus(Trip.TripStatus.CONFIRMED);
  syncCurrentDelegationStatus(trip);
  Trip savedTrip = repository.save(trip);
  tripRealtimePublisher.publishUpdated(savedTrip);
  tripMail.notifyTrip(savedTrip, TripMailService.Notice.CONFIRMED);
  return savedTrip;
}

private void syncCurrentDelegationStatus(Trip trip) {
  if (trip == null || trip.getId() == null || trip.getVendor() == null || trip.getVendor().getId() == null) {
    return;
  }
  vendorDelegationHistoryRepository
      .findFirstByTrip_IdAndToVendor_IdAndIsDeletedFalseOrderByDelegatedAtDesc(
          trip.getId(), trip.getVendor().getId())
      .ifPresent(delegation -> {
        delegation.setDelegationStatus(trip.getTripStatus());
        vendorDelegationHistoryRepository.save(delegation);
      });
}

@Override
public TripCountResponseDto getTripCounts(
    UUID tenantId, Long startDate, Long endDate,
    UUID organisationId, UUID vendorId, UUID driverId, UUID vehicleId) {
  if (tenantId == null || startDate == null || endDate == null || startDate > endDate) {
    throw new IllegalArgumentException("tenantId and a valid startDate/endDate range are required");
  }

  long totalTrips = repository.countTripsForAnalysis(
      tenantId, startDate, endDate, organisationId, vendorId, driverId, vehicleId);
  long completedTrips = repository.countCompletedTripsForAnalysis(
      tenantId, startDate, endDate, Trip.TripStatus.COMPLETED,
      organisationId, vendorId, driverId, vehicleId);

  return new TripCountResponseDto(totalTrips, completedTrips, tenantId, startDate, endDate);
}
}
