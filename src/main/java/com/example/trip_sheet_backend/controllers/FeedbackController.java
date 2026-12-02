package com.example.trip_sheet_backend.controllers;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.example.trip_sheet_backend.dtos.TripDtos.TripFeedbackRequestDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripFeedbackResponseDTO;
import com.example.trip_sheet_backend.models.TripFeedback;
import com.example.trip_sheet_backend.response_setups.ApiResponse;
import com.example.trip_sheet_backend.services.TripFeedbackService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/feedback")
@Validated
public class FeedbackController {

    private final TripFeedbackService tripFeedbackService;

    public FeedbackController(TripFeedbackService tripFeedbackService) {
        this.tripFeedbackService = tripFeedbackService;
    }

    @PreAuthorize("permitAll()")
    @PostMapping("/submit")
    public ResponseEntity<ApiResponse<?>> submitFeedback(
            @RequestParam("token") String token,
            @Valid @RequestBody TripFeedbackRequestDTO request) {
        try {
            Optional<TripFeedback> feedback = tripFeedbackService.submitFeedback(token, request);
            if (feedback.isEmpty()) {
                return ResponseEntity.ok(new ApiResponse<>(true, "We received your feedback, thanks", null));
            }

            TripFeedbackResponseDTO response = TripFeedbackResponseDTO.fromEntity(feedback.get());
            return ResponseEntity.ok(new ApiResponse<>(true, "Feedback submitted successfully", response));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(new ApiResponse<>(false, ex.getMessage(), null));
        }
    }

    @PreAuthorize("hasRole('GUEST')")
    @GetMapping("/mine")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMyFeedback(
            Pageable pageable, HttpServletRequest request) {
        UUID userId = (UUID) request.getAttribute("userId");
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated passenger is required");
        }

        Page<TripFeedbackResponseDTO> result = tripFeedbackService
                .getFeedbackForPassenger(userId, pageable)
                .map(TripFeedbackResponseDTO::fromEntity);
        return ResponseEntity.ok(new ApiResponse<>(true, "Passenger feedback fetched successfully", pageResponse(result)));
    }

    @PreAuthorize("hasAuthority('CAN_READ_TRIP')")
    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getTenantFeedback(
            Pageable pageable, HttpServletRequest request) {
        UUID tenantId = (UUID) request.getAttribute("tenantId");
        if (tenantId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tenant-scoped feedback access is required");
        }

        Page<TripFeedbackResponseDTO> result = tripFeedbackService
                .getFeedbackForTenant(tenantId, pageable)
                .map(TripFeedbackResponseDTO::fromEntity);
        return ResponseEntity.ok(new ApiResponse<>(true, "Trip feedback fetched successfully", pageResponse(result)));
    }

    private Map<String, Object> pageResponse(Page<TripFeedbackResponseDTO> result) {
        Map<String, Object> response = new HashMap<>();
        response.put("data", result.getContent());
        response.put("currentPage", result.getNumber());
        response.put("pageSize", result.getSize());
        response.put("currentPageCount", result.getNumberOfElements());
        response.put("totalItems", result.getTotalElements());
        response.put("totalPages", result.getTotalPages());
        response.put("isFirst", result.isFirst());
        response.put("isLast", result.isLast());
        response.put("hasNext", result.hasNext());
        response.put("hasPrevious", result.hasPrevious());
        response.put("page", result.getNumber());
        response.put("size", result.getSize());
        return response;
    }
}