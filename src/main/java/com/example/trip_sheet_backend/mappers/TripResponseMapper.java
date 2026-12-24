package com.example.trip_sheet_backend.mappers;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.example.trip_sheet_backend.dtos.TripDtos.TripBasicRelationResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripLabelResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripPassengerCustomFieldValueResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripRelationResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripStopResponseDTO;
import com.example.trip_sheet_backend.dtos.TripDtos.TripStopPassengerRequestDTO;
import com.example.trip_sheet_backend.models.DispatchCenter;
import com.example.trip_sheet_backend.models.Driver;
import com.example.trip_sheet_backend.models.DutyType;
import com.example.trip_sheet_backend.models.PeopleTenant;
import com.example.trip_sheet_backend.models.Tenant;
import com.example.trip_sheet_backend.models.Trip;
import com.example.trip_sheet_backend.models.TripPassengerCustomFieldValue;
import com.example.trip_sheet_backend.models.TripStop;
import com.example.trip_sheet_backend.models.VehicleType;

public final class TripResponseMapper {

    private TripResponseMapper() {
    }

    public static TripResponseDTO toDTO(Trip trip, UUID viewerTenantId) {
        TripResponseDTO dto = new TripResponseDTO();

        if (trip.getId() != null) {
            dto.setId(trip.getId().toString());
        }
        if (trip.getParentTrip() != null && trip.getParentTrip().getId() != null) {
            dto.setParentTripId(trip.getParentTrip().getId().toString());
        }
        if (trip.getTripSummary() != null && trip.getTripSummary().getId() != null) {
            dto.setTripSummaryId(trip.getTripSummary().getId().toString());
            dto.setTripRouteUrl(trip.getTripSummary().getTripRouteUrl());
            dto.setTripRouteGpsKm(trip.getTripSummary().getTripRouteGpsKm());
        }

        dto.setTripCode(trip.getTripCode());
        if (trip.getLabels() != null) {
            dto.setLabels(trip.getLabels().stream()
                .filter(label -> label != null && label.getId() != null)
                .map(label -> new TripLabelResponseDTO(
                    label.getId().toString(),
                    label.getName(),
                    label.getColor()))
                .toList());
            dto.setLabelIds(trip.getLabels().stream()
                .filter(label -> label != null && label.getId() != null)
                .map(label -> label.getId().toString())
                .toList());
        } else {
            dto.setLabels(Collections.emptyList());
            dto.setLabelIds(Collections.emptyList());
        }
        if (trip.getLabelId() != null) {
            dto.setLabelId(trip.getLabelId().toString());
        }
        dto.setTripStatus(trip.getTripStatus());
        dto.setIsShareToPartner(trip.getIsShareToPartner());
        dto.setPartnerResponseStatus(trip.getPartnerResponseStatus());
        if (trip.getAssignedByVendor() != null && trip.getVendor() != null
                && viewerTenantId != null && Objects.equals(viewerTenantId, trip.getVendor().getId())) {
            dto.setDelegationStatus(trip.getTripStatus());
        }
        dto.setTripType(trip.getTripType());
        dto.setTripCategory(trip.getTripCategory());
        dto.setRecurrenceInterval(trip.getRecurrenceInterval());
        dto.setDaysOfWeek(trip.getDaysOfWeek());
        dto.setRecurrenceFrequency(trip.getRecurrenceFrequency());
        dto.setAirportTransferType(trip.getAirportTransferType());
        dto.setCity(trip.getCity());

        dto.setVendor(toTenantRelation(trip.getVendor()));
        boolean hideOrganisation = viewerTenantId != null
            && trip.getVendor() != null && trip.getVendor().getId() != null
            && Objects.equals(viewerTenantId, trip.getVendor().getId())
            && trip.getAssignedByVendor() != null && trip.getAssignedByVendor().getId() != null
            && !Objects.equals(viewerTenantId, trip.getAssignedByVendor().getId());
        dto.setOrganisation(hideOrganisation ? null : toTenantRelation(trip.getOrganisation()));
        dto.setClientVendor(toTenantRelation(trip.getClientVendor()));
        dto.setAssignedByVendor(toTenantRelation(trip.getAssignedByVendor()));
        dto.setPreviousVendor(toTenantRelation(trip.getPreviousVendor()));

        dto.setDriver(toDriverRelation(trip.getDriver()));
        dto.setVehicle(toVehicleRelation(trip));
        dto.setDispatchCenter(toDispatchCenterRelation(trip.getDispatchCenter()));
        dto.setVehicleType(toVehicleTypeRelation(trip.getVehicleType()));
        dto.setDutyType(toDutyTypeRelation(trip.getDutyType()));
        dto.setBooker(toPeopleRelation(trip.getBooker()));

        if (trip.getPassengers() == null) {
            dto.setPassengers(Collections.emptyList());
        } else {
            dto.setPassengers(trip.getPassengers().stream()
                .map(TripResponseMapper::toPeopleRelation)
                .toList());
        }

            dto.setPassengerCustomFieldValues(toPassengerCustomFieldValueDTOs(trip.getPassengerCustomFieldValues()));

        dto.setNotes(trip.getNotes());
        dto.setPickupTime(trip.getPickupTime());
        dto.setStartDate(trip.getStartDate());
        dto.setEndDate(trip.getEndDate());
        dto.setStartOtp(trip.getStartOtp());
        dto.setEndOtp(trip.getEndOtp());
        dto.setIsManualTrip(trip.getIsManualTrip());

        dto.setStops(toStopDTOs(trip.getStops()));

        return dto;
    }

    private static List<TripStopResponseDTO> toStopDTOs(List<TripStop> stops) {
        if (stops == null) {
            return Collections.emptyList();
        }

        return stops.stream().map(stop -> {
            TripStopResponseDTO stopDTO = new TripStopResponseDTO();
            if (stop.getId() != null) {
                stopDTO.setId(stop.getId().toString());
            }
            stopDTO.setSequenceNumber(stop.getSequenceNumber());
            stopDTO.setStopType(stop.getStopType());
            stopDTO.setAddressText(stop.getAddressText());
            stopDTO.setFormattedAddress(stop.getFormattedAddress());
            stopDTO.setLatitude(stop.getLatitude());
            stopDTO.setLongitude(stop.getLongitude());
            stopDTO.setAccurate(stop.getAccurate());
            if (stop.getPassengers() != null) {
                stopDTO.setPassengers(stop.getPassengers().stream().map(item -> {
                    TripStopPassengerRequestDTO passengerDTO = new TripStopPassengerRequestDTO();
                    passengerDTO.setPassengerId(item.getPassengerId().toString());
                    passengerDTO.setPickupTime(item.getPickupTime());
                    return passengerDTO;
                }).toList());
            }
            return stopDTO;
        }).toList();
    }

    private static List<TripPassengerCustomFieldValueResponseDTO> toPassengerCustomFieldValueDTOs(
        List<TripPassengerCustomFieldValue> values) {
        if (values == null) {
            return Collections.emptyList();
        }

        return values.stream().map(item -> {
            TripPassengerCustomFieldValueResponseDTO dto = new TripPassengerCustomFieldValueResponseDTO();
            if (item.getId() != null) {
                dto.setId(item.getId().toString());
            }
            dto.setPassenger(toPeopleRelation(item.getPassenger()));
            dto.setCustomField(toCustomFieldRelation(item.getCustomField()));
            dto.setValue(item.getValue());
            return dto;
        }).toList();
    }

    private static TripBasicRelationResponseDTO toCustomFieldRelation(com.example.trip_sheet_backend.models.CustomField customField) {
        if (customField == null) {
            return null;
        }

        TripBasicRelationResponseDTO ref = new TripBasicRelationResponseDTO();
        if (customField.getId() != null) {
            ref.setId(customField.getId().toString());
        }
        ref.setName(customField.getName());
        return ref;
    }

    private static TripRelationResponseDTO toTenantRelation(Tenant tenant) {
        if (tenant == null) {
            return null;
        }

        TripRelationResponseDTO ref = new TripRelationResponseDTO();
        if (tenant.getId() != null) {
            ref.setId(tenant.getId().toString());
        }
        ref.setName(tenant.getTenantName());
        ref.setPhone(null);
        return ref;
    }

    private static TripRelationResponseDTO toDriverRelation(Driver driver) {
        if (driver == null) {
            return null;
        }

        TripRelationResponseDTO ref = new TripRelationResponseDTO();
        if (driver.getId() != null) {
            ref.setId(driver.getId().toString());
        }
        ref.setName(driver.getFullName());
        String phone = null;
        if (driver.getAccount() != null) {
            phone = driver.getAccount().getPhone();
        }
        ref.setPhone(phone);
        return ref;
    }

    private static TripBasicRelationResponseDTO toVehicleRelation(Trip trip) {
        if (!trip.hasAssignedVehicle()) {
            return null;
        }

        TripBasicRelationResponseDTO ref = new TripBasicRelationResponseDTO();
        var id = trip.getVehicle() != null ? trip.getVehicle().getId() : trip.getSupplierVehicle().getId();
        if (id != null) {
            ref.setId(id.toString());
        }
        ref.setName(trip.assignedVehicleNumber());
        return ref;
    }

    private static TripBasicRelationResponseDTO toDispatchCenterRelation(DispatchCenter dispatchCenter) {
        if (dispatchCenter == null) {
            return null;
        }

        TripBasicRelationResponseDTO ref = new TripBasicRelationResponseDTO();
        if (dispatchCenter.getId() != null) {
            ref.setId(dispatchCenter.getId().toString());
        }
        ref.setName(dispatchCenter.getName());
        return ref;
    }

    private static TripBasicRelationResponseDTO toVehicleTypeRelation(VehicleType vehicleType) {
        if (vehicleType == null) {
            return null;
        }

        TripBasicRelationResponseDTO ref = new TripBasicRelationResponseDTO();
        if (vehicleType.getId() != null) {
            ref.setId(vehicleType.getId().toString());
        }
        ref.setName(vehicleType.getDefaultName());
        return ref;
    }

    private static TripBasicRelationResponseDTO toDutyTypeRelation(DutyType dutyType) {
        if (dutyType == null) {
            return null;
        }

        TripBasicRelationResponseDTO ref = new TripBasicRelationResponseDTO();
        if (dutyType.getId() != null) {
            ref.setId(dutyType.getId().toString());
        }
        ref.setName(dutyType.getName());
        return ref;
    }

    private static TripRelationResponseDTO toPeopleRelation(PeopleTenant people) {
        if (people == null) {
            return null;
        }

        TripRelationResponseDTO ref = new TripRelationResponseDTO();
        if (people.getId() != null) {
            ref.setId(people.getId().toString());
        }
        ref.setName(people.getName());
        ref.setPhone(people.getPhone());
        return ref;
    }
}
