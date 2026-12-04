package com.example.trip_sheet_backend.controllers;

import java.util.UUID;
import java.util.Map;
import java.util.List;
import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.trip_sheet_backend.dtos.TripDtos.TripAllotRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripAttentionCheckRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripAttentionResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripArrivedRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripCountResponseDto;
import com.example.trip_sheet_backend.dtos.TripDtos.TripCreateRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripDispatchRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripLocationRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripLocationResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripDropRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.ManualTripExecuteRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripLabelAssignRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripPartnerVendorAssignRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripPartnerResponseRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSupplierAllotRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripOrganisationVendorAssignRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripStartRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripStopRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripStopPassengerRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSosRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSosResolveRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSosResolutionResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSosResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripSummaryResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripUpdateRequestDTO;
import com.example.trip_sheet_backend.mappers.TripResponseMapper;
import com.example.trip_sheet_backend.mappers.TripSummaryResponseMapper;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripAttention;
import com.example.trip_sheet_backend.models.TripSummary;
import com.example.trip_sheet_backend.models.UserAccount;
import com.example.trip_sheet_backend.response_setups.ApiResponse;
import com.example.trip_sheet_backend.services.TripService.TripServiceImp;
import com.example.trip_sheet_backend.services.TripService.TripAttentionService;
import com.example.trip_sheet_backend.services.TripService.TripLocationService;
import com.example.trip_sheet_backend.services.TripSosService;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/trips")
public class TripController {

  private final TripServiceImp tripServiceImp;
  private final TripLocationService tripLocationService;
  private final TripSosService tripSosService;
  private final TripAttentionService tripAttentionService;

  public TripController(
      TripServiceImp tripServiceImp,
      TripLocationService tripLocationService,
      TripSosService tripSosService,
      TripAttentionService tripAttentionService) {
    this.tripServiceImp = tripServiceImp;
    this.tripLocationService = tripLocationService;
    this.tripSosService = tripSosService;
    this.tripAttentionService = tripAttentionService;
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/sos")
  public ResponseEntity<ApiResponse<TripSosResponseDTO>> triggerSosFromApp(
      @PathVariable UUID id,
      @RequestBody TripSosRequestDTO request,
      HttpServletRequest httpRequest) {
    try {
      UUID userId = (UUID) httpRequest.getAttribute("createdBy");
      TripSosResponseDTO response = TripSosResponseDTO.from(
          tripSosService.triggerFromApp(id, userId, request));
      return ResponseEntity.ok(new ApiResponse<>(true, "SOS alert recorded", response));
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP') or hasRole('GUEST') or hasRole('SUPER_ADMIN')")
  @PostMapping("/{id}/sos/resolve")
  public ResponseEntity<ApiResponse<TripSosResolutionResponseDTO>> resolveSos(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) TripSosResolveRequestDTO request,
      HttpServletRequest httpRequest) {
    try {
      UUID userId = (UUID) httpRequest.getAttribute("createdBy");
      UUID tenantId = (UUID) httpRequest.getAttribute("tenantId");
      UserAccount user = (UserAccount) httpRequest.getAttribute("user");
      String role = user != null && user.getRole() != null ? user.getRole().getName() : null;
      boolean superAdmin = Boolean.TRUE.equals(httpRequest.getAttribute("isSuperAdmin"));
      TripSosResolutionResponseDTO response = tripSosService.resolveFromAuthenticatedUser(
          id, userId, tenantId, role, superAdmin, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "SOS alert resolved", response));
    } catch (AccessDeniedException ex) {
      return ResponseEntity.status(403).body(new ApiResponse<>(false, ex.getMessage(), null));
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("permitAll()")
  @PostMapping("/{id}/sos/resolve/guest")
  public ResponseEntity<ApiResponse<TripSosResolutionResponseDTO>> resolveSosFromEmailLink(
      @PathVariable UUID id,
      @Valid @RequestBody TripSosResolveRequestDTO request) {
    try {
      TripSosResolutionResponseDTO response = tripSosService.resolveFromEmailLink(id, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "SOS alert resolved", response));
    } catch (AccessDeniedException ex) {
      return ResponseEntity.status(403).body(new ApiResponse<>(false, ex.getMessage(), null));
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("permitAll()")
  @PostMapping("/{id}/sos/guest")
  public ResponseEntity<ApiResponse<TripSosResponseDTO>> triggerSosFromEmailLink(
      @PathVariable UUID id,
      @RequestBody TripSosRequestDTO request) {
    try {
      TripSosResponseDTO response = TripSosResponseDTO.from(
          tripSosService.triggerFromEmailLink(id, request));
      return ResponseEntity.ok(new ApiResponse<>(true, "SOS alert recorded", response));
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PostMapping("/{id}/location")
  public ResponseEntity<ApiResponse<TripLocationResponseDTO>> recordLocation(
      @PathVariable UUID id,
      @RequestHeader(name = "X-Trip-Tracking-Token", required = false) String trackingToken,
      @Valid @RequestBody TripLocationRequestDTO location) {
    try {
      TripLocationResponseDTO saved = tripLocationService.record(id, trackingToken, location);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip location recorded", saved));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(401).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_READ_TRIP')")
  @GetMapping("/{id}/location")
  public ResponseEntity<ApiResponse<TripLocationResponseDTO>> getLatestLocation(
      @PathVariable UUID id, HttpServletRequest request) {
    try {
      UUID tenantId = (UUID) request.getAttribute("tenantId");
      TripLocationResponseDTO latest = tripLocationService.latest(id, tenantId);
      return ResponseEntity.ok(new ApiResponse<>(true, "Latest trip location fetched", latest));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(404).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_READ_TRIP')")
  @GetMapping("/{id}/locations")
  public ResponseEntity<ApiResponse<Map<String, Object>>> getLocationHistory(
      @PathVariable UUID id,
      @RequestParam(required = false) Long from,
      @RequestParam(required = false) Long to,
      @RequestParam(defaultValue = "0") Integer page,
      @RequestParam(defaultValue = "500") Integer size,
      HttpServletRequest request) {
    try {
      UUID tenantId = (UUID) request.getAttribute("tenantId");
      var result = tripLocationService.history(id, tenantId, from, to, page, size);
      Map<String, Object> response = new java.util.LinkedHashMap<>();
      response.put("data", result.getContent());
      response.put("page", result.getNumber());
      response.put("size", result.getSize());
      response.put("totalItems", result.getTotalElements());
      response.put("totalPages", result.getTotalPages());
      response.put("hasNext", result.hasNext());
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip location history fetched", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(404).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_CREATE_TRIP')")
  @PostMapping("/create")
  public ResponseEntity<ApiResponse<TripResponseDTO>> createTrip(
      HttpServletRequest request,
      @Valid @RequestBody TripCreateRequestDTO createTripDto
  ) {
    UUID createdBy = (UUID) request.getAttribute("createdBy");
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");

    if (tokenTenant == null) {
      throw new RuntimeException("Tenant not found in token");
    }

    validatePickupAssignments(createTripDto.getPassengerIds(), createTripDto.getStops());

    Trip trip = tripServiceImp.createTrip(createTripDto, tokenTenant, createdBy);
    TripResponseDTO response = mapTripForViewer(trip, request);

    return ResponseEntity.ok(
        new ApiResponse<>(true, "Trip created successfully!", response)
    );
  }

  @PreAuthorize("hasAuthority('CAN_CREATE_TRIP')")
  @PostMapping("/bulk-create")
  @Transactional
  public ResponseEntity<ApiResponse<List<TripResponseDTO>>> createBulkTrips(
      HttpServletRequest request,
      @Valid @RequestBody List<TripCreateRequestDTO> createTripDtos
  ) {
    UUID createdBy = (UUID) request.getAttribute("createdBy");
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");

    if (tokenTenant == null) {
      throw new RuntimeException("Tenant not found in token");
    }

    createTripDtos.forEach(dto -> validatePickupAssignments(dto.getPassengerIds(), dto.getStops()));

    List<Trip> trips = tripServiceImp.createBulkTrips(createTripDtos, tokenTenant, createdBy);
    List<TripResponseDTO> response = mapTripsForViewer(trips, request);

    return ResponseEntity.ok(
        new ApiResponse<>(true, "Bulk trips created successfully!", response)
    );
  }

  @PreAuthorize("hasAuthority('CAN_READ_TRIP')")
  @GetMapping("/summary/{tripSummaryId}")
  @Transactional(readOnly = true)
  public ResponseEntity<ApiResponse<TripSummaryResponseDTO>> getSummaryById(
      @PathVariable @NotNull UUID tripSummaryId,
      HttpServletRequest request
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    TripSummary summary = tripServiceImp.findTripSummaryByIdResource(tenantId, tripSummaryId);
    if (summary == null) {
      return ResponseEntity.ok(new ApiResponse<>(false, "Trip summary not found", null));
    }
    return ResponseEntity.ok(new ApiResponse<>(true, "Trip summary fetched successfully!", TripSummaryResponseMapper.toDTO(summary, tenantId)));
  }

  @PreAuthorize("hasAuthority('CAN_READ_TRIP')")
  @GetMapping("/{id}")
  @Transactional(readOnly = true)
  public ResponseEntity<ApiResponse<TripResponseDTO>> getById(
      @PathVariable @NotNull UUID id,
      HttpServletRequest request
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");

    Trip trip = tripServiceImp.findByIdResource(tenantId, id);
    if (trip == null || Boolean.TRUE.equals(trip.getIsDeleted())) {
      return ResponseEntity.ok(new ApiResponse<>(false, "Trip not found", null));
    }

    TripResponseDTO response = mapTripForViewer(trip, request);
    // return (ApiResponse<Trip>) (ApiResponse) new ApiResponse<>(true, "Trip fetched successfully!", response);
    return ResponseEntity.ok(new ApiResponse<>(true, "Trip fetched successfully!", response));

  }

  @PreAuthorize("hasAuthority('CAN_READ_TRIP')")
  @GetMapping
  @Transactional(readOnly = true)
  public ResponseEntity<ApiResponse<Map<String, Object>>> getAll(@RequestParam Map<String, Object> filters,
    Pageable pageable,
    HttpServletRequest request) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");

    Integer size = parseInt(filters.get("size"), null);
    if (size == null) {
      size = parseInt(filters.get("limit"), 10);
    }

    Integer page = parseInt(filters.get("page"), null);
    if (page == null) {
      Integer skip = parseInt(filters.get("skip"), 0);
      page = size > 0 ? Math.max(skip / size, 0) : 0;
    }

    Sort sort = Sort.by(Sort.Direction.ASC, "pickupTime");
    if (pageable != null && pageable.getSort().isSorted()) {
      sort = pageable.getSort();
    }

    Pageable effectivePageable = PageRequest.of(
        Math.max(page, 0),
        Math.max(size, 1),
        sort);

    List<String> globalSearchValues = extractSearchValues(filters, request);

    Map<String, Object> effectiveFilters = new java.util.HashMap<>();
    if (filters != null) {
      for (String key : filters.keySet()) {
        if (!key.equals("skip") && !key.equals("limit") && !key.equals("searchValue") &&
            !key.equals("page") && !key.equals("size") && !key.equals("sort")) {
          effectiveFilters.put(key, filters.get(key));
        }
      }
    }

    Page<Trip> result = tripServiceImp.searchResourcesWithGlobalSearch(tenantId, effectiveFilters, globalSearchValues, effectivePageable);

    List<TripResponseDTO> data = mapTripsForViewer(result.getContent(), request);

    Map<String, Object> response = new java.util.HashMap<>();
    response.put("data", data);
    response.put("currentPage", result.getNumber());
    response.put("pageSize", result.getSize());
    response.put("currentPageCount", result.getNumberOfElements());
    response.put("totalItems", result.getTotalElements());
    response.put("totalPages", result.getTotalPages());
    response.put("isFirst", result.isFirst());
    response.put("isLast", result.isLast());
    response.put("hasNext", result.hasNext());
    response.put("hasPrevious", result.hasPrevious());
    response.put("page", page);
    response.put("size", size);

    return ResponseEntity.ok(new ApiResponse<>(true, "Trips fetched successfully!", response));
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PostMapping("/needs-attention/check")
  public ResponseEntity<ApiResponse<List<TripAttentionResponseDTO>>> checkTripsNeedingAttention(
      @Valid @RequestBody TripAttentionCheckRequestDTO body,
      HttpServletRequest request) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    try {
      List<TripAttentionResponseDTO> response = tripAttentionService
          .check(tenantId, body.getFromDate(), body.getToDate())
          .stream()
          .map(result -> new TripAttentionResponseDTO(
              mapTripForViewer(result.trip(), request, result.reasons()),
              result.reasons()))
          .toList();
      return ResponseEntity.ok(new ApiResponse<>(
          true, "Trips needing attention fetched successfully", response));
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  private Integer parseInt(Object value, Integer defaultValue) {
    if (value == null) {
      return defaultValue;
    }
    try {
      return Integer.parseInt(value.toString());
    } catch (Exception ex) {
      return defaultValue;
    }
  }

  private List<String> extractSearchValues(Map<String, Object> filters, HttpServletRequest request) {
    String[] rawValues = request.getParameterValues("searchValue");
    if (rawValues != null && rawValues.length > 0) {
      return java.util.Arrays.stream(rawValues)
          .map(this::sanitizeSearchValue)
          .filter(value -> value != null && !value.isBlank())
          .toList();
    }

    if (filters == null || filters.get("searchValue") == null) {
      return List.of();
    }

    String sanitizedValue = sanitizeSearchValue(filters.get("searchValue").toString());
    return sanitizedValue == null || sanitizedValue.isBlank() ? List.of() : List.of(sanitizedValue);
  }

  private String sanitizeSearchValue(String value) {
    if (value == null) {
      return null;
    }

    String trimmedValue = value.trim();
    if (trimmedValue.length() >= 2 && trimmedValue.startsWith("\"") && trimmedValue.endsWith("\"")) {
      return trimmedValue.substring(1, trimmedValue.length() - 1).trim();
    }

    return trimmedValue;
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/{id}")
  @Transactional
  public ResponseEntity<ApiResponse<TripResponseDTO>> update(
      @PathVariable @NotNull UUID id,
      @Valid @RequestBody TripUpdateRequestDTO payload,
      HttpServletRequest request
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UUID updatedBy = (UUID) request.getAttribute("createdBy");

    Trip existingTrip = tripServiceImp.findByIdResource(tenantId, id);
    if (existingTrip == null || Boolean.TRUE.equals(existingTrip.getIsDeleted())) {
      return ResponseEntity.status(404).body(new ApiResponse<>(false, "Trip not found", null));
    }

    Trip updatedTrip = tripServiceImp.updateTrip(tenantId, tokenTenant, id, payload, updatedBy);

    if (updatedTrip == null) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, "Trip updation failed", null));
    }

    TripResponseDTO response = mapTripForViewer(updatedTrip, request);
    return ResponseEntity.ok(new ApiResponse<>(true, "Trip updated successfully!", response));
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/mark-manual/{id}")
  public ResponseEntity<ApiResponse<TripResponseDTO>> markAsManualTrip(
      @PathVariable @NotNull UUID id,
      HttpServletRequest request
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");

    try {
      Trip updatedTrip = tripServiceImp.markTripAsManual(tenantId, id, updatedBy);
      return ResponseEntity.ok(new ApiResponse<>(
          true,
          "Trip marked as manual successfully!",
          mapTripForViewer(updatedTrip, request)
      ));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_DELETE_TRIP')")
  @DeleteMapping("/{id}")
  public ResponseEntity<ApiResponse<Void>> delete(@PathVariable @NotNull UUID id, HttpServletRequest request) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    UUID deletedBy = (UUID) request.getAttribute("createdBy");

    Trip trip = tripServiceImp.findByIdResource(tenantId, id);
    if (trip == null || Boolean.TRUE.equals(trip.getIsDeleted())) {
      return ResponseEntity.status(404).body(new ApiResponse<>(false, "Trip not found", null));
    }

    tripServiceImp.deleteTrip(tenantId, id, deletedBy);
    return ResponseEntity.ok(new ApiResponse<>(true, "Trip deleted successfully!", null));
  }

  @PreAuthorize("hasAuthority('CAN_READ_TRIP')")
  @GetMapping("/parent-child-trips/{id}")
  
  public ResponseEntity<ApiResponse<List<TripResponseDTO>>> getParentAndChildTrips(
      @PathVariable @NotNull UUID id,
      HttpServletRequest request
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");

    List<Trip> trips = tripServiceImp.getParentAndChildTrips(tenantId, id);
    List<TripResponseDTO> response = mapTripsForViewer(trips, request);

    return ResponseEntity.ok(new ApiResponse<>(
        true,
        "Parent and child trips fetched successfully!",
        response
    ));
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/split/{id}")
  public ResponseEntity<ApiResponse<?>> splitChildTrip(
      @PathVariable @NotNull UUID id,
      HttpServletRequest request
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");

    try {
      Trip splitTrip = tripServiceImp.splitChildTrip(tenantId, id);
      TripResponseDTO response = mapTripForViewer(splitTrip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip split from parent successfully!", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  // @PreAuthorize("hasAuthority('CAN_DISPATCH_TRIP')")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('CAN_DISPATCH_TRIP')")
  @PutMapping("/dispatch/{id}")
  public ResponseEntity<ApiResponse<?>> dispatchTrip(
      @PathVariable @NotNull UUID id,
      HttpServletRequest request,
      @Valid @RequestBody TripDispatchRequestDTO dispatchData
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UserAccount user = (UserAccount) request.getAttribute("user");

    String rolename = user.getRole().getName().toString();
    if (!rolename.equals("ADMIN") || rolename.equals("DRIVER") || rolename.equals("GUEST")) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "You don't have permission to dispatch trips", null));
    }

    try {
      Trip dispatchedTrip = tripServiceImp.dispatchTrip(tenantId, tokenTenant, user, id, dispatchData);
      if (dispatchedTrip.getDriver() == null || dispatchedTrip.getDriver().getId() == null) {
        return ResponseEntity.status(400).body(new ApiResponse<>(false, "Driver must be assigned before dispatching the trip", null));
      }

      TripResponseDTO response = mapTripForViewer(dispatchedTrip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip dispatched successfully!", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasRole('ADMIN') or hasAuthority('CAN_DISPATCH_TRIP')")
  @PutMapping("/arrived/{id}")
  public ResponseEntity<ApiResponse<?>> arrivedTrip(
      @PathVariable @NotNull UUID id,
      HttpServletRequest request,
      @Valid @RequestBody TripArrivedRequestDTO arrivedData
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UserAccount user = (UserAccount) request.getAttribute("user");

    String rolename = user.getRole().getName().toString();
    if (!rolename.equals("ADMIN") || rolename.equals("DRIVER") || rolename.equals("GUEST")) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "You don't have permission to makrk it as arrived trip", null));
    }

    try {
      Trip arrivedTrip = tripServiceImp.arrivedTrip(tenantId, tokenTenant, user, id, arrivedData);
      TripResponseDTO response = mapTripForViewer(arrivedTrip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip marked as arrived successfully!", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasRole('ADMIN') or hasAuthority('CAN_DISPATCH_TRIP')")
  @PutMapping("/start/{id}")
  public ResponseEntity<ApiResponse<?>> startTrip(
      @PathVariable @NotNull UUID id,
      HttpServletRequest request,
      @Valid @RequestBody TripStartRequestDTO startData
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UserAccount user = (UserAccount) request.getAttribute("user");

    String rolename = user.getRole().getName().toString();
    if (!rolename.equals("ADMIN") || rolename.equals("DRIVER") || rolename.equals("GUEST")) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "You don't have permission to start trips", null));
    }

    try {
      Trip startedTrip = tripServiceImp.startTrip(tenantId, tokenTenant, user, id, startData);
      TripResponseDTO response = mapTripForViewer(startedTrip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip started successfully!", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasRole('ADMIN') or hasAuthority('CAN_DISPATCH_TRIP')")
  @PutMapping("/drop/{id}")
  public ResponseEntity<ApiResponse<?>> dropTrip(
      @PathVariable @NotNull UUID id,
      HttpServletRequest request,
      @Valid @RequestBody TripDropRequestDTO dropData
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UserAccount user = (UserAccount) request.getAttribute("user");

    String rolename = user.getRole().getName().toString();
    if (!rolename.equals("ADMIN") || rolename.equals("DRIVER") || rolename.equals("GUEST")) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "You don't have permission to mark as driver dropped guest", null));
    }

    try {
      Trip droppedTrip = tripServiceImp.dropTrip(tenantId, tokenTenant, user, id, dropData);
      TripResponseDTO response = mapTripForViewer(droppedTrip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip completed successfully!", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/execute-manual/{id}")
  public ResponseEntity<ApiResponse<TripResponseDTO>> executeManualTrip(
      @PathVariable @NotNull UUID id,
      @RequestBody ManualTripExecuteRequestDTO executeData,
      HttpServletRequest request
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UserAccount user = (UserAccount) request.getAttribute("user");

    try {
      Trip completedTrip = tripServiceImp.executeManualTrip(tenantId, tokenTenant, user, id, executeData);
      return ResponseEntity.ok(new ApiResponse<>(
          true,
          "Manual trip executed and completed successfully!",
          mapTripForViewer(completedTrip, request)
      ));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/assign-label/{tripId}")
  public ResponseEntity<ApiResponse<?>> assignLabelToTrip(
      @PathVariable @NotNull UUID tripId,
      @Valid @RequestBody TripLabelAssignRequestDTO payload,
      HttpServletRequest request
  ) {
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UUID tokenTenantId = (UUID) request.getAttribute("tenantId");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");

    try {
      Trip trip = tripServiceImp.assignLabelToTrip(tokenTenant, tokenTenantId, tripId, payload, updatedBy);
      TripResponseDTO response = mapTripForViewer(trip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Labels assigned to trip successfully", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasRole('ADMIN')")
  @PutMapping("/clear-alotment/{tripId}")
  public ResponseEntity<ApiResponse<?>> clearTripAllotment(
      @PathVariable @NotNull UUID tripId,
      HttpServletRequest request
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");
    try {
      Trip trip = tripServiceImp.clearTripAllotment(tenantId, tripId, updatedBy);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip allotment cleared successfully!", mapTripForViewer(trip, request)));
    } catch (RuntimeException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasRole('ADMIN')")
  @PutMapping("/cancel/{tripId}")
  public ResponseEntity<ApiResponse<?>> cancelTrip(
      @PathVariable @NotNull UUID tripId,
      HttpServletRequest request
  ) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");
    try {
      Trip trip = tripServiceImp.cancelTrip(tenantId, tripId, updatedBy);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip cancelled successfully!", mapTripForViewer(trip, request)));
    } catch (RuntimeException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasRole('ADMIN')")
  @PutMapping("/re-allot/{tripId}")
  public ResponseEntity<ApiResponse<?>> reallotTrip(
      @PathVariable @NotNull UUID tripId,
      HttpServletRequest request,
      @Valid @RequestBody TripAllotRequestDTO allotData
  ) {
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    UserAccount user = (UserAccount) request.getAttribute("user");
    try {
      Trip trip = tripServiceImp.reallotDriverVehicle(tokenTenant, tenantId, user, tripId, allotData);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip re-allotted successfully!", mapTripForViewer(trip, request)));
    } catch (RuntimeException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasRole('ADMIN')")
  @PutMapping("/allot/{tripId}")
  public ResponseEntity<ApiResponse<?>> reassignTrip(
      @PathVariable @NotNull UUID tripId,
      HttpServletRequest request,
      @Valid @RequestBody TripAllotRequestDTO allotData
  ) {
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");
    UUID tokenTenantId = (UUID) request.getAttribute("tenantId");
    UserAccount user = (UserAccount) request.getAttribute("user");

    String rolename = user.getRole().getName().toString();
    if (!rolename.equals("ADMIN") || rolename.equals("DRIVER") || rolename.equals("GUEST")) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "You don't have permission to allot trips", null));
    }
    try {
      Trip reassignedTrip = tripServiceImp.allotDriverVehicle(tokenTenant, tokenTenantId, user, tripId, allotData);
      TripResponseDTO response = mapTripForViewer(reassignedTrip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip reassigned successfully!", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/assign-partner/{tripId}")
  public ResponseEntity<ApiResponse<?>> assignTripToPartnerVendor(
      @PathVariable @NotNull UUID tripId,
      @Valid @RequestBody TripPartnerVendorAssignRequestDTO payload,
      HttpServletRequest request
  ) {
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UUID tokenTenantId = (UUID) request.getAttribute("tenantId");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");
    UserAccount user = (UserAccount) request.getAttribute("user");

    String rolename = user.getRole().getName().toString();
    if (!rolename.equals("ADMIN") || rolename.equals("DRIVER") || rolename.equals("GUEST")) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "You don't have permission to assign-partner to trips", null));
    }

    try {
      Trip trip = tripServiceImp.assignTripToPartnerVendor(tokenTenant, tokenTenantId, tripId, payload, updatedBy);
      TripResponseDTO response = mapTripForViewer(trip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip assigned to partner vendor successfully", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_READ_TRIP')")
  @GetMapping("/shared-with-me")
  public ResponseEntity<ApiResponse<List<TripResponseDTO>>> getPendingSharedTrips(HttpServletRequest request) {
    Tenant tenant = (Tenant) request.getAttribute("tenant");
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    if (tenant == null || tenant.getTenantType() != Tenant.TenantType.VENDOR) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "Only vendor tenants can view shared trips", null));
    }
    List<TripResponseDTO> trips = mapTripsForViewer(
        tripServiceImp.findPendingSharedTrips(tenantId), request);
    return ResponseEntity.ok(new ApiResponse<>(true, "Pending shared trips fetched successfully", trips));
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/shared-with-me/{tripId}/response")
  public ResponseEntity<ApiResponse<TripResponseDTO>> respondToSharedTrip(
      @PathVariable UUID tripId,
      @Valid @RequestBody TripPartnerResponseRequestDTO payload,
      HttpServletRequest request) {
    Tenant tenant = (Tenant) request.getAttribute("tenant");
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");
    if (tenant == null || tenant.getTenantType() != Tenant.TenantType.VENDOR) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "Only vendor tenants can respond to shared trips", null));
    }
    try {
      Trip trip = tripServiceImp.respondToSharedTrip(tenantId, tripId, payload.getAccepted(), updatedBy);
      String message = Boolean.TRUE.equals(payload.getAccepted()) ? "Shared trip accepted" : "Shared trip declined";
      return ResponseEntity.ok(new ApiResponse<>(true, message, mapTripForViewer(trip, request)));
    } catch (RuntimeException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/allot/supplier/{tripId}")
  public ResponseEntity<ApiResponse<?>> allotTripToSupplier(
      @PathVariable @NotNull UUID tripId,
      @Valid @RequestBody TripSupplierAllotRequestDTO payload,
      HttpServletRequest request
  ) {
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UUID tokenTenantId = (UUID) request.getAttribute("tenantId");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");
    try {
      Trip trip = tripServiceImp.allotTripToSupplier(tokenTenant, tokenTenantId, tripId, payload, updatedBy);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip allotted to supplier successfully", mapTripForViewer(trip, request)));
    } catch (RuntimeException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/assign-vendor/{tripId}")
  public ResponseEntity<ApiResponse<?>> assignVendorToTrip(
      @PathVariable @NotNull UUID tripId,
      @Valid @RequestBody TripOrganisationVendorAssignRequestDTO payload,
      HttpServletRequest request
  ) {
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UUID tokenTenantId = (UUID) request.getAttribute("tenantId");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");
    UserAccount user = (UserAccount) request.getAttribute("user");

    String rolename = user.getRole().getName().toString();
    if (!rolename.equals("ADMIN") || rolename.equals("DRIVER") || rolename.equals("GUEST")) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "You don't have permission to assign-vendor to trips", null));
    }

    try {
      Trip trip = tripServiceImp.assignVendorToTrip(tokenTenant, tokenTenantId, tripId, payload, updatedBy);
      TripResponseDTO response = mapTripForViewer(trip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Vendor assigned to trip successfully", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  @PreAuthorize("hasAuthority('CAN_UPDATE_TRIP')")
  @PutMapping("/confirm-trip/{tripId}")
  public ResponseEntity<ApiResponse<?>> confirmTrip(
      @PathVariable @NotNull UUID tripId,
      HttpServletRequest request
  ) {
    Tenant tokenTenant = (Tenant) request.getAttribute("tenant");
    UUID updatedBy = (UUID) request.getAttribute("updatedBy");
    UserAccount user = (UserAccount) request.getAttribute("user");

    String rolename = user.getRole().getName().toString();
    if (!rolename.equals("ADMIN") || rolename.equals("DRIVER") || rolename.equals("GUEST")) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, "You don't have permission to confirm trips", null));
    }
    try {
      Trip trip = tripServiceImp.confirmTrip(tokenTenant, tripId, updatedBy);
      TripResponseDTO response = mapTripForViewer(trip, request);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip confirmed successfully", response));
    } catch (RuntimeException ex) {
      return ResponseEntity.status(400).body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }

  private TripResponseDTO mapTripForViewer(Trip trip, HttpServletRequest request) {
    UUID viewerTenantId = (UUID) request.getAttribute("tenantId");
    TripResponseDTO response = TripResponseMapper.toDTO(trip, viewerTenantId);
    List<TripAttention.Reason> reasons =
        tripAttentionService.currentReasons(List.of(trip.getId()))
            .getOrDefault(trip.getId(), List.of());
    applyAttention(response, reasons);
    return response;
  }

  private TripResponseDTO mapTripForViewer(
      Trip trip,
      HttpServletRequest request,
      List<TripAttention.Reason> reasons) {
    TripResponseDTO response = TripResponseMapper.toDTO(
        trip, (UUID) request.getAttribute("tenantId"));
    applyAttention(response, reasons);
    return response;
  }

  private List<TripResponseDTO> mapTripsForViewer(List<Trip> trips, HttpServletRequest request) {
    UUID viewerTenantId = (UUID) request.getAttribute("tenantId");
    List<TripResponseDTO> responses = trips.stream()
        .map(trip -> TripResponseMapper.toDTO(trip, viewerTenantId))
        .toList();
    Map<UUID, List<TripAttention.Reason>> reasonsByTrip =
        tripAttentionService.currentReasons(trips.stream().map(Trip::getId).toList());
    for (int index = 0; index < trips.size(); index++) {
      Trip trip = trips.get(index);
      applyAttention(
          responses.get(index),
          reasonsByTrip.getOrDefault(trip.getId(), List.of()));
    }
    return responses;
  }

  private void applyAttention(
      TripResponseDTO response,
      List<TripAttention.Reason> reasons) {
    response.setNeedsAttention(!reasons.isEmpty());
    response.setAttentionReasons(reasons);
  }

  private void validatePickupAssignments(List<String> passengerIds, List<TripStopRequestDTO> stops) {
    if (passengerIds == null || passengerIds.isEmpty()) return;
    if (stops == null || stops.isEmpty()) {
      throw new IllegalArgumentException("Stops with passenger pickup assignments are required when passengerIds are provided");
    }

    java.util.Set<String> expected = new java.util.HashSet<>(passengerIds);
    java.util.Set<String> assigned = new java.util.HashSet<>();
    for (TripStopRequestDTO stop : stops) {
      if (stop.getStopType() != com.example.trip_sheet_backend.models.TripStop.StopType.PICKUP) continue;
      if (stop.getPassengers() == null || stop.getPassengers().isEmpty()) {
        throw new IllegalArgumentException("Every pickup stop must list its passengers and pickup times");
      }
      for (TripStopPassengerRequestDTO passenger : stop.getPassengers()) {
        if (!expected.contains(passenger.getPassengerId())) {
          throw new IllegalArgumentException("Pickup stop passenger must be included in passengerIds");
        }
        if (!assigned.add(passenger.getPassengerId())) {
          throw new IllegalArgumentException("Each passenger must have exactly one pickup stop");
        }
      }
    }
    if (!assigned.equals(expected)) {
      throw new IllegalArgumentException("Each passenger must be assigned to a pickup stop with a pickupTime");
    }
  }

  @PreAuthorize("hasRole('ADMIN')")
  @GetMapping("/count")
  public ResponseEntity<ApiResponse<TripCountResponseDto>> getTripCounts(
      @RequestParam Long startDate,
      @RequestParam Long endDate,
      @RequestParam(required = false) UUID organisationId,
      @RequestParam(required = false) UUID vendorId,
      @RequestParam(required = false) UUID driverId,
      @RequestParam(required = false) UUID vehicleId,
      HttpServletRequest request) {
    UUID tenantId = (UUID) request.getAttribute("tenantId");
    if (tenantId == null) {
      return ResponseEntity.status(401)
          .body(new ApiResponse<>(false, "Tenant not found in token", null));
    }

    try {
      TripCountResponseDto counts = tripServiceImp.getTripCounts(
          tenantId, startDate, endDate, organisationId, vendorId, driverId, vehicleId);
      return ResponseEntity.ok(new ApiResponse<>(true, "Trip counts fetched successfully", counts));
    } catch (IllegalArgumentException ex) {
      return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
    }
  }
}
