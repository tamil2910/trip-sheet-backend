package com.example.trip_sheet_backend.services.VehicleService;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.server.ResponseStatusException;

import com.example.trip_sheet_backend.common.services.GlobalBaseServiceImp;
import com.example.trip_sheet_backend.common.services.UniqueCodeGeneratorService;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.NearbyFreeVehicleDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleAvailabilityResponseDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleAvailabilityResponseDto.Booking;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleAvailabilityResponseDto.Stop;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleCodeLookupResponseDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleCreateOrLinkResponseDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleDriverMappingResponseDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleDriverMappingResponseDto.VehicleSummary;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleInfoDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleTenantResponseDto;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleUpdateRequestDto;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.Trip.TripStatus;
import com.example.trip_sheet_backend.models.TripLocationUpdate;
import com.example.trip_sheet_backend.models.TripStop;
import com.example.trip_sheet_backend.models.Vehicle;
import com.example.trip_sheet_backend.models.VehicleType;
import com.example.trip_sheet_backend.models.VehicleTenantMapping;
import com.example.trip_sheet_backend.models.VehicleTypeCustomName;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.repositories.TripLocationUpdateRepository;
import com.example.trip_sheet_backend.repositories.VehicleDriverMappingRepository;
import com.example.trip_sheet_backend.repositories.VehicleRepository;
import com.example.trip_sheet_backend.repositories.VehicleTenantMappingRepository;
import com.example.trip_sheet_backend.repositories.VehicleTypeCustomNamesRepository;
import com.example.trip_sheet_backend.repositories.VehicleTypeRepository;
import com.example.trip_sheet_backend.services.RailwayBucketStorageService;

import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

@Service
public class VehicleServiceImp extends GlobalBaseServiceImp<Vehicle, UUID> implements VehicleService {
  private static final String VEHICLE_CODE_PREFIX = "VEH";
  private static final List<TripStatus> ACTIVE_TRIP_STATUSES =
      List.of(TripStatus.DISPATCHED, TripStatus.ARRIVED, TripStatus.STARTED);
  private static final List<TripStatus> RELEASED_BOOKING_STATUSES = List.of(
      TripStatus.CANCELLED, TripStatus.VENDOR_CANCELLED, TripStatus.FAILED,
      TripStatus.NO_SHOW, TripStatus.EXPIRED, TripStatus.DRIVER_REJECTED);

  private final VehicleRepository repository;
  private final TripRepository tripRepository;
  private final TripLocationUpdateRepository tripLocationUpdateRepository;
  private final VehicleDriverMappingRepository vehicleDriverMappingRepository;
  private final VehicleTenantMappingRepository vehicleTenantMappingRepository;
  private final VehicleTypeCustomNamesRepository vehicleTypeCustomNamesRepository;
  private final VehicleTypeRepository vehicleTypeRepository;
  private final UniqueCodeGeneratorService uniqueCodeGeneratorService;
  private final ModelMapper mapper;
  private final RailwayBucketStorageService bucketStorage;

  public VehicleServiceImp(
      VehicleRepository repository,
      TripRepository tripRepository,
      TripLocationUpdateRepository tripLocationUpdateRepository,
      VehicleDriverMappingRepository vehicleDriverMappingRepository,
      VehicleTenantMappingRepository vehicleTenantMappingRepository,
      VehicleTypeCustomNamesRepository vehicleTypeCustomNamesRepository,
      VehicleTypeRepository vehicleTypeRepository,
      UniqueCodeGeneratorService uniqueCodeGeneratorService,
      ModelMapper mapper,
      RailwayBucketStorageService bucketStorage
  ) {
    super(repository);
    this.repository = repository;
    this.tripRepository = tripRepository;
    this.tripLocationUpdateRepository = tripLocationUpdateRepository;
    this.vehicleDriverMappingRepository = vehicleDriverMappingRepository;
    this.vehicleTenantMappingRepository = vehicleTenantMappingRepository;
    this.vehicleTypeCustomNamesRepository = vehicleTypeCustomNamesRepository;
    this.vehicleTypeRepository = vehicleTypeRepository;
    this.uniqueCodeGeneratorService = uniqueCodeGeneratorService;
    this.mapper = mapper;
    this.bucketStorage = bucketStorage;
  }

  @Override
  public Vehicle findByVehicleNumberAndTenantId(String vehicleNumber, UUID tenantId) {
    return repository.findByVehicleNumberAndTenant_Id(vehicleNumber, tenantId);
  }

  @Override
  public Vehicle findByVehicleNumber(String vehicleNumber) {
    return repository.findByVehicleNumber(vehicleNumber);
  }

  @Transactional(readOnly = true)
  @Override
  public Page<VehicleTenantResponseDto> getVehiclesByTenant(Tenant tokenTenant, Map<String, Object> filters, Pageable pageable) {
    validateTenant(tokenTenant);

    Specification<VehicleTenantMapping> specification = buildVehicleTenantSpecification(tokenTenant.getId(), filters);
    return vehicleTenantMappingRepository.findAll(specification, pageable)
        .map(VehicleTenantResponseDto::fromEntity);
  }

  @Transactional(readOnly = true)
  @Override
  public List<VehicleSummary> getActiveVehicles(Tenant tokenTenant, long startDate, long endDate) {
    return findVehiclesOnActiveTrips(tokenTenant, startDate, endDate).stream()
        .map(VehicleSummary::fromEntity)
        .toList();
  }

  @Transactional(readOnly = true)
  @Override
  public List<VehicleDriverMappingResponseDto> getActiveVehiclesWithDrivers(
      Tenant tokenTenant, long startDate, long endDate
  ) {
    List<Vehicle> vehicles = findVehiclesOnActiveTrips(tokenTenant, startDate, endDate);
    return addDriverMappings(tokenTenant.getId(), vehicles);
  }

  @Transactional(readOnly = true)
  @Override
  public VehicleAvailabilityResponseDto getVehicleAvailability(Tenant tokenTenant, long startDate, long endDate) {
    validateTenant(tokenTenant);
    validateDateRange(startDate, endDate);

    UUID tenantId = tokenTenant.getId();
    List<Vehicle> vehicles = vehicleTenantMappingRepository.findActiveVehiclesByTenantId(tenantId);
    if (vehicles.isEmpty()) {
      return new VehicleAvailabilityResponseDto(startDate, endDate, List.of(), List.of(), 0, 0);
    }

    List<UUID> vehicleIds = vehicles.stream().map(Vehicle::getId).toList();
    List<Booking> bookings = tripRepository.findVehicleBookings(
            tenantId, vehicleIds, startDate, endDate, RELEASED_BOOKING_STATUSES, Trip.PartnerResponseStatus.ACCEPTED)
        .stream()
        .map(trip -> {
          long startTime = trip.getStartDate() != null ? trip.getStartDate() : trip.getPickupTime();
          long endTime = trip.getEndDate() != null ? trip.getEndDate() : startTime;
          UUID driverId = trip.getDriver() != null ? trip.getDriver().getId() : null;
          List<Stop> stops = trip.getStops().stream()
              .sorted(Comparator.comparing(TripStop::getSequenceNumber, Comparator.nullsLast(Comparator.naturalOrder())))
              .map(stop -> new Stop(stop.getSequenceNumber(), stop.getStopType(),
                  stop.getFormattedAddress() != null && !stop.getFormattedAddress().isBlank()
                      ? stop.getFormattedAddress() : stop.getAddressText()))
              .toList();
          return new Booking(trip.getId(), trip.getTripCode(), trip.getVehicle().getId(), driverId,
              trip.getTripStatus(), startTime, endTime, trip.getTripType(), trip.getTripCategory(),
              trip.getDutyType() != null ? trip.getDutyType().getName() : null,
              trip.getCity(), trip.getPickupTime(), stops);
        })
        .toList();
    long bookedCount = bookings.stream().map(Booking::vehicleId).distinct().count();

    return new VehicleAvailabilityResponseDto(startDate, endDate, addDriverMappings(tenantId, vehicles),
        bookings, vehicles.size() - bookedCount, bookedCount);
  }

  @Transactional(readOnly = true)
  @Override
  public List<NearbyFreeVehicleDto> getNearbyFreeVehicles(
      Tenant tokenTenant, double latitude, double longitude, double radiusKm
  ) {
    validateTenant(tokenTenant);
    if (!validCoordinates(latitude, longitude) || !Double.isFinite(radiusKm) || radiusKm <= 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "lat must be between -90 and 90, lng between -180 and 180, and radiusKm must be positive");
    }

    UUID tenantId = tokenTenant.getId();
    List<Vehicle> vehicles = vehicleTenantMappingRepository.findActiveVehiclesByTenantId(tenantId);
    if (vehicles.isEmpty()) {
      return List.of();
    }
    List<UUID> vehicleIds = vehicles.stream().map(Vehicle::getId).toList();
    Set<UUID> activeIds = Set.copyOf(
        tripRepository.findVehicleIdsOnActiveDuties(vehicleIds, ACTIVE_TRIP_STATUSES, TripStatus.SOS));
    List<Vehicle> freeVehicles = vehicles.stream()
        .filter(vehicle -> !activeIds.contains(vehicle.getId()))
        .toList();
    if (freeVehicles.isEmpty()) {
      return List.of();
    }

    List<UUID> freeIds = freeVehicles.stream().map(Vehicle::getId).toList();
    Map<UUID, TripLocationUpdate> latestPoints = new HashMap<>();
    for (TripLocationUpdate point : tripLocationUpdateRepository.findLastVisiblePointsByVehicle(
        freeIds, tenantId, Instant.now().toEpochMilli(), Trip.PartnerResponseStatus.ACCEPTED)) {
      latestPoints.putIfAbsent(point.getTrip().getVehicle().getId(), point);
    }

    List<NearbyFreeVehicleDto> nearby = new ArrayList<>();
    for (VehicleDriverMappingResponseDto row : addDriverMappings(tenantId, freeVehicles)) {
      TripLocationUpdate point = latestPoints.get(row.getVehicle().getId());
      if (point != null && validCoordinates(point.getLatitude(), point.getLongitude())) {
        double distanceKm = distanceKm(latitude, longitude, point.getLatitude(), point.getLongitude());
        if (distanceKm <= radiusKm) {
          nearby.add(new NearbyFreeVehicleDto(row.getVehicle(), row.getDriver(), distanceKm, point.getRecordedAt()));
        }
      }
    }
    nearby.sort(Comparator.comparingDouble(NearbyFreeVehicleDto::distanceKm));
    return nearby;
  }

  private boolean validCoordinates(double latitude, double longitude) {
    return latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
  }

  private double distanceKm(double fromLat, double fromLng, double toLat, double toLng) {
    double latitudeSine = Math.sin(Math.toRadians(toLat - fromLat) / 2);
    double longitudeSine = Math.sin(Math.toRadians(toLng - fromLng) / 2);
    double haversine = latitudeSine * latitudeSine + longitudeSine * longitudeSine
        * Math.cos(Math.toRadians(fromLat)) * Math.cos(Math.toRadians(toLat));
    return 2 * 6371.0088 * Math.asin(Math.sqrt(Math.min(1, haversine)));
  }

  private List<VehicleDriverMappingResponseDto> addDriverMappings(UUID tenantId, List<Vehicle> vehicles) {
    if (vehicles.isEmpty()) {
      return List.of();
    }

    List<UUID> vehicleIds = vehicles.stream().map(Vehicle::getId).toList();
    Map<UUID, VehicleDriverMappingResponseDto> mappingsByVehicle = new HashMap<>();
    for (var mapping : vehicleDriverMappingRepository
        .findAllByTenant_IdAndVehicle_IdInAndIsActiveTrueAndIsDeletedFalseOrderById(
            tenantId, vehicleIds)) {
      mappingsByVehicle.putIfAbsent(mapping.getVehicle().getId(), VehicleDriverMappingResponseDto.fromEntity(mapping));
    }

    List<VehicleDriverMappingResponseDto> response = new ArrayList<>(vehicles.size());
    for (Vehicle vehicle : vehicles) {
      VehicleDriverMappingResponseDto mapping = mappingsByVehicle.get(vehicle.getId());
      response.add(mapping != null ? mapping
          : new VehicleDriverMappingResponseDto(null, null, null, VehicleSummary.fromEntity(vehicle)));
    }
    return response;
  }

  private List<Vehicle> findVehiclesOnActiveTrips(Tenant tokenTenant, long startDate, long endDate) {
    validateTenant(tokenTenant);
    validateDateRange(startDate, endDate);
    return tripRepository.findVehiclesOnActiveTrips(tokenTenant.getId(), startDate, endDate,
        ACTIVE_TRIP_STATUSES, TripStatus.SOS, Trip.PartnerResponseStatus.ACCEPTED);
  }

  private void validateDateRange(long startDate, long endDate) {
    if (startDate > endDate) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must be on or before endDate");
    }
  }

  @Transactional(readOnly = true)
  @Override
  public VehicleTenantResponseDto getVehicleByTenant(Tenant tokenTenant, UUID vehicleId) {
    VehicleTenantMapping mapping = getTenantVehicleMapping(tokenTenant, vehicleId);
    return VehicleTenantResponseDto.fromEntity(mapping);
  }

  @Transactional(readOnly = true)
  @Override
  public VehicleCodeLookupResponseDto getVehicleByUniqueCode(Tenant tokenTenant, String uniqueCode) {
    validateTenant(tokenTenant);
    String normalizedCode = normalizeCode(uniqueCode);
    if (normalizedCode == null) {
      throw new RuntimeException("Vehicle unique code is required");
    }

    Vehicle vehicle = repository.findByVehicleUniqueCode(normalizedCode)
        .orElseThrow(() -> new RuntimeException("Vehicle not found for unique code: " + normalizedCode));
    vehicle = ensureVehicleUniqueCode(vehicle);

    VehicleTenantMapping mapping = vehicleTenantMappingRepository
        .findByVehicle_IdAndTenant_Id(vehicle.getId(), tokenTenant.getId())
        .orElse(null);

    return VehicleCodeLookupResponseDto.fromEntity(vehicle, tokenTenant, mapping);
  }

  @Transactional(rollbackFor = Exception.class)
  @Override
  public VehicleTenantResponseDto updateVehicleByTenant(
      Tenant tokenTenant,
      UUID vehicleId,
      VehicleUpdateRequestDto body,
      UUID updatedBy
  ) {
    VehicleTenantMapping mapping = getTenantVehicleMapping(tokenTenant, vehicleId);
    Vehicle vehicle = ensureVehicleUniqueCode(mapping.getVehicle());

    String normalizedVehicleNumber = normalize(body.getVehicleNumber());
    if (normalizedVehicleNumber != null) {
      VehicleTenantMapping existingByNumber = vehicleTenantMappingRepository
          .findByTenant_IdAndVehicle_VehicleNumber(tokenTenant.getId(), normalizedVehicleNumber)
          .orElse(null);
      if (existingByNumber != null && !existingByNumber.getVehicle().getId().equals(vehicle.getId())) {
        throw new RuntimeException("Vehicle number already exists for this tenant");
      }
      vehicle.setVehicleNumber(normalizedVehicleNumber);
    }

    String normalizedModelName = normalizeText(body.getModelName());
    if (normalizedModelName != null) {
      vehicle.setModelName(normalizedModelName);
    }

    if (body.getVehicleTypeId() != null) {
      vehicle.setVehicleType(resolveVehicleType(body.getVehicleTypeId(), tokenTenant));
    }

    if (body.getFuelType() != null) vehicle.setFuelType(body.getFuelType());
    if (body.getColour() != null) vehicle.setColour(body.getColour());
    if (body.getDescription() != null) vehicle.setDescription(body.getDescription());
    if (body.getLeftSideUrl() != null) vehicle.setLeftSideUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getLeftSideUrl()));
    if (body.getRightSideUrl() != null) vehicle.setRightSideUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getRightSideUrl()));
    if (body.getBackSideUrl() != null) vehicle.setBackSideUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getBackSideUrl()));
    if (body.getFrontSideUrl() != null) vehicle.setFrontSideUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getFrontSideUrl()));
    if (body.getVehProfileUrl() != null) vehicle.setVehProfileUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getVehProfileUrl()));
    if (body.getRegisteredOwnerName() != null) vehicle.setRegisteredOwnerName(body.getRegisteredOwnerName());
    if (body.getRegistrationDate() != null) vehicle.setRegistrationDate(body.getRegistrationDate());
    if (body.getChassisNumber() != null) vehicle.setChassisNumber(body.getChassisNumber());
    if (body.getEngineNumber() != null) vehicle.setEngineNumber(body.getEngineNumber());
    if (body.getInsuranceCompanyName() != null) vehicle.setInsuranceCompanyName(body.getInsuranceCompanyName());
    if (body.getPolicyNumber() != null) vehicle.setPolicyNumber(body.getPolicyNumber());
    if (body.getIssueDate() != null) vehicle.setIssueDate(body.getIssueDate());
    if (body.getDueDate() != null) vehicle.setDueDate(body.getDueDate());
    if (body.getPremiumAmount() != null) vehicle.setPremiumAmount(body.getPremiumAmount());
    if (body.getCoverAmount() != null) vehicle.setCoverAmount(body.getCoverAmount());

    vehicle.setUpdatedBy(updatedBy.toString());
    Vehicle savedVehicle = update(vehicle.getId(), vehicle);
    mapping.setVehicle(savedVehicle);
    mapping.setUpdatedBy(updatedBy.toString());
    VehicleTenantMapping savedMapping = vehicleTenantMappingRepository.save(mapping);
    return VehicleTenantResponseDto.fromEntity(savedMapping);
  }

  @Override
  public Vehicle create(Vehicle payload) {
    ensureVehicleUniqueCode(payload);
    return repository.save(payload);
  }

  @Override
  public Vehicle update(UUID id, Vehicle payload) {
    Vehicle existing = repository.findById(id)
        .orElseThrow(() -> new RuntimeException("Vehicle not found"));

    if (payload.getId() == null) {
      payload.setId(existing.getId());
    }

    if (payload.getVehicleUniqueCode() == null) {
      payload.setVehicleUniqueCode(existing.getVehicleUniqueCode());
    }

    ensureVehicleUniqueCode(payload);
    return repository.save(payload);
  }

  @Transactional(rollbackFor = Exception.class)
  @Override
  public VehicleCreateOrLinkResponseDto createOrLinkVehicle(VehicleInfoDto body, Tenant tokenTenant, UUID createdBy) {
    if (tokenTenant == null) {
      throw new RuntimeException("Tenant not found in token");
    }

    String normalizedVehicleNumber = normalize(body.getVehicleNumber());
    if (normalizedVehicleNumber == null) {
      throw new RuntimeException("Vehicle number is required");
    }

    Vehicle existingVehicle = repository.findByTenant_IdAndVehicleNumber(
      tokenTenant.getId(),
      normalizedVehicleNumber
    ).orElse(null);

    if (existingVehicle != null) {
      existingVehicle = ensureVehicleUniqueCode(existingVehicle);

      VehicleTenantMapping existingMapping = vehicleTenantMappingRepository
          .findByVehicle_IdAndTenant_Id(existingVehicle.getId(), tokenTenant.getId())
          .orElse(null);

      if (existingMapping != null) {
        return VehicleCreateOrLinkResponseDto.fromEntity(
            "VEHICLE_ALREADY_LINKED",
            existingVehicle,
            existingMapping,
            true
        );
      }

      VehicleTenantMapping linkedMapping = createVehicleTenantMapping(existingVehicle, tokenTenant, createdBy);
      return VehicleCreateOrLinkResponseDto.fromEntity("VEHICLE_LINKED", existingVehicle, linkedMapping, true);
    }

    Vehicle vehicle = mapper.map(body, Vehicle.class);
    vehicle.setLeftSideUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getLeftSideUrl()));
    vehicle.setRightSideUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getRightSideUrl()));
    vehicle.setBackSideUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getBackSideUrl()));
    vehicle.setFrontSideUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getFrontSideUrl()));
    vehicle.setVehProfileUrl(bucketStorage.storeIfBase64("vehicle-photos", body.getVehProfileUrl()));
    vehicle.setTenant(tokenTenant);
    vehicle.setVehicleNumber(normalizedVehicleNumber);
    vehicle.setVehicleType(resolveVehicleType(body.getVehicleTypeId(), tokenTenant));
    vehicle.setCreatedBy(createdBy.toString());
    vehicle.setUpdatedBy(createdBy.toString());
    vehicle.setIsActive(true);

    ensureVehicleUniqueCode(vehicle);
    Vehicle savedVehicle = repository.save(vehicle);
    VehicleTenantMapping mapping = createVehicleTenantMapping(savedVehicle, tokenTenant, createdBy);
    return VehicleCreateOrLinkResponseDto.fromEntity("VEHICLE_CREATED", savedVehicle, mapping, false);
  }

  private VehicleTenantMapping createVehicleTenantMapping(Vehicle vehicle, Tenant tenant, UUID createdBy) {
    return vehicleTenantMappingRepository.findByVehicle_IdAndTenant_Id(vehicle.getId(), tenant.getId())
        .orElseGet(() -> {
          VehicleTenantMapping mapping = new VehicleTenantMapping();
          mapping.setVehicle(vehicle);
          mapping.setTenant(tenant);
          mapping.setActive(true);
          mapping.setLinkedAt(Instant.now().toEpochMilli());
          mapping.setCreatedBy(createdBy.toString());
          mapping.setUpdatedBy(createdBy.toString());
          return vehicleTenantMappingRepository.save(mapping);
        });
  }

  private VehicleTenantMapping getTenantVehicleMapping(Tenant tokenTenant, UUID vehicleId) {
    validateTenant(tokenTenant);
    return vehicleTenantMappingRepository.findByTenant_IdAndVehicle_Id(tokenTenant.getId(), vehicleId)
        .orElseThrow(() -> new RuntimeException("Vehicle not found for this tenant"));
  }

  private void validateTenant(Tenant tokenTenant) {
    if (tokenTenant == null) {
      throw new RuntimeException("Tenant not found in token");
    }
  }

  private VehicleType resolveVehicleType(String vehicleTypeIdentifier, Tenant tokenTenant) {
    validateTenant(tokenTenant);

    if (vehicleTypeIdentifier == null || vehicleTypeIdentifier.trim().isEmpty()) {
      throw new RuntimeException("Vehicle type ID is required");
    }

    UUID vehicleTypeId;
    try {
      vehicleTypeId = UUID.fromString(vehicleTypeIdentifier);
    } catch (IllegalArgumentException ex) {
      throw new RuntimeException("Invalid vehicle type ID");
    }

    VehicleTypeCustomName customName = vehicleTypeCustomNamesRepository
        .findByIdAndTenant_Id(vehicleTypeId, tokenTenant.getId())
        .orElseGet(() -> vehicleTypeCustomNamesRepository
            .findByVehicleType_IdAndTenant_Id(vehicleTypeId, tokenTenant.getId())
            .orElse(null));

    if (customName != null) {
      return customName.getVehicleType();
    }

    return vehicleTypeRepository.findById(vehicleTypeId)
        .orElseThrow(() -> new RuntimeException("Vehicle type not found for ID: " + vehicleTypeIdentifier));
  }

  private Vehicle ensureVehicleUniqueCode(Vehicle vehicle) {
    String existingCode = vehicle.getVehicleUniqueCode();
    if (existingCode != null && !existingCode.trim().isEmpty()) {
      return vehicle;
    }

    vehicle.setVehicleUniqueCode(
        uniqueCodeGeneratorService.generateUniqueCode(VEHICLE_CODE_PREFIX, repository::existsByVehicleUniqueCode)
    );

    if (vehicle.getId() != null) {
      return repository.save(vehicle);
    }

    return vehicle;
  }

  private String normalize(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed.toUpperCase(Locale.ROOT);
  }

  private String normalizeCode(String value) {
    return normalize(value);
  }

  private String normalizeText(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private Specification<VehicleTenantMapping> buildVehicleTenantSpecification(UUID tenantId, Map<String, Object> filters) {
    return (root, query, cb) -> {
      query.distinct(true);

      List<Predicate> predicates = new ArrayList<>();
      predicates.add(cb.equal(root.join("tenant").get("id"), tenantId));

      if (filters == null || filters.isEmpty()) {
        return cb.and(predicates.toArray(new Predicate[0]));
      }

      filters.forEach((key, value) -> {
        if (value == null || value.toString().trim().isEmpty() || isReservedFilter(key)) {
          return;
        }

        try {
          Path<?> path = resolveVehicleFilterPath(root, key);
          if (path == null) {
            return;
          }

          Class<?> fieldType = path.getJavaType();
          String stringValue = value.toString().trim();

          if (fieldType.equals(String.class)) {
            predicates.add(cb.like(cb.lower(path.as(String.class)), "%" + stringValue.toLowerCase(Locale.ROOT) + "%"));
          } else if (fieldType.equals(UUID.class)) {
            predicates.add(cb.equal(path, UUID.fromString(stringValue))); 
          } else if (fieldType.isEnum()) {
            Object enumValue = Arrays.stream(fieldType.getEnumConstants())
                .filter(enumConstant -> enumConstant.toString().equalsIgnoreCase(stringValue))
                .findFirst()
                .orElse(null);
            if (enumValue != null) {
              predicates.add(cb.equal(path, enumValue));
            }
          } else {
            predicates.add(cb.equal(path, convertValue(fieldType, stringValue)));
          }
        } catch (Exception ignored) {
          // ignore invalid filters so one bad param does not break the list endpoint
        }
      });

      return cb.and(predicates.toArray(new Predicate[0]));
    };
  }

  private boolean isReservedFilter(String key) {
    return "page".equalsIgnoreCase(key) || "size".equalsIgnoreCase(key) || "sort".equalsIgnoreCase(key);
  }

  private Path<?> resolveVehicleFilterPath(Root<VehicleTenantMapping> root, String key) {
    try {
      return switch (key) {
        case "mappingId", "id" -> root.get("id");
        case "activeForTenant" -> root.get("active");
        case "linkedAt" -> root.get("linkedAt");
        case "tenantId" -> root.join("tenant").get("id");
        case "vehicleId" -> root.join("vehicle").get("id");
        case "vehicleUniqueCode" -> root.join("vehicle").get("vehicleUniqueCode");
        case "vehicleNumber" -> root.join("vehicle").get("vehicleNumber");
        case "modelName" -> root.join("vehicle").get("modelName");
        case "description" -> root.join("vehicle").get("description");
        case "colour" -> root.join("vehicle").get("colour");
        case "fuelType" -> root.join("vehicle").get("fuelType");
        case "registeredOwnerName" -> root.join("vehicle").get("registeredOwnerName");
        case "vehicleTypeId" -> root.join("vehicle").join("vehicleType").get("id");
        case "vehicleTypeName" -> root.join("vehicle").join("vehicleType").get("defaultName");
        default -> {
          try {
            yield root.get(key);
          } catch (IllegalArgumentException ex) {
            try {
              yield root.join("vehicle").get(key);
            } catch (IllegalArgumentException innerEx) {
              yield null;
            }
          }
        }
      };
    } catch (Exception ex) {
      return null;
    }
  }

  private Object convertValue(Class<?> fieldType, String value) {
    if (fieldType.equals(Integer.class) || fieldType.equals(int.class)) {
      return Integer.parseInt(value);
    }
    if (fieldType.equals(Long.class) || fieldType.equals(long.class)) {
      return Long.parseLong(value);
    }
    if (fieldType.equals(Boolean.class) || fieldType.equals(boolean.class)) {
      return Boolean.parseBoolean(value);
    }
    if (fieldType.equals(Double.class) || fieldType.equals(double.class)) {
      return Double.parseDouble(value);
    }
    return value;
  }
}
