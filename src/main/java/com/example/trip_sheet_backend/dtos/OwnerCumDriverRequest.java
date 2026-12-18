package com.example.trip_sheet_backend.dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import com.example.trip_sheet_backend.dtos.DriverVehicleDtos.VehicleInfoDto.TypeFuel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record OwnerCumDriverRequest(
    UUID tenantId,
    @AssertTrue Boolean isOwnerCumDriver,
    @Valid @NotNull DriverInfo driverInfo,
    @Valid @NotNull VehicleInfo vehicleInfo,
    @NotEmpty List<@NotNull @Valid Rate> rateCardItems) {

  public record Update(@Valid @NotNull DriverInfo driverInfo, @Valid @NotNull VehicleInfo vehicleInfo,
      @Size(min = 1) List<@NotNull @Valid Rate> rateCardItems) {}

  public record Rates(@NotEmpty List<@NotNull @Valid Rate> rateCardItems) {}

  public record Status(@NotNull Boolean active) {}

  public record Conversion(@NotNull UUID partnerVendorId, @NotBlank String city,
      @NotNull @Positive Long validFrom, @NotNull @Positive Long validTo,
      @PositiveOrZero Integer paymentTimelineInDays) {}

  public record DriverInfo(
      @NotBlank @Size(max = 180) String fullName,
      @NotBlank @Pattern(regexp = "\\+?[0-9]{7,15}") String phoneNumber,
      @Email String email,
      @NotBlank @Size(max = 64) String licenceNumber,
      @NotNull @FutureOrPresent LocalDate licenceExpiry,
      String bloodGroup) {}

  public record VehicleInfo(
      @NotBlank @Size(max = 40) String registrationNumber,
      @NotBlank @Size(min = 2, max = 20) String model,
      @NotNull UUID vehicleTypeId,
      @NotNull TypeFuel fuelType,
      String colour) {}

  public record Rate(
      @NotNull UUID dutyTypeId,
      @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal baseFare,
      @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal extraKmCharges,
      @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal extraHrCharges) {}
}
