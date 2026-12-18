package com.example.trip_sheet_backend.services.TripBillingService;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.example.trip_sheet_backend.models.DispatchCenter;
import com.example.trip_sheet_backend.models.DutyType;
import com.example.trip_sheet_backend.models.TripSummary;
import com.example.trip_sheet_backend.models.VendorOrganisation;
import com.example.trip_sheet_backend.models.VendorPartner;

record LocalBilling(String structure, Integer minKm, Integer maxKm, Integer minHr, Integer maxHr,
                    Integer packageKm, Integer packageHr) {
  private static final long HOUR = 3_600_000L;

  static LocalBilling from(VendorOrganisation link, DutyType duty) {
    return new LocalBilling(link.getLocalBillingStructure(), link.getMinGtgKmLimit(), link.getMaxGtgKmLimit(),
        link.getMinGtgHrLimit(), link.getMaxGtgHrLimit(), duty.getKm(), duty.getHr());
  }

  static LocalBilling from(VendorPartner link, DutyType duty) {
    return new LocalBilling(link.getLocalBillingStructure(), link.getMinGtgKmLimit(), link.getMaxGtgKmLimit(),
        link.getMinGtgHrLimit(), link.getMaxGtgHrLimit(), duty.getKm(), duty.getHr());
  }

  record Usage(long km, long millis, long extraKm, BigDecimal extraHours) {}
  private record Garage(long km, long millis) {}

  Usage calculate(TripSummary summary, DispatchCenter center, double radiusKm) {
    Garage garage = switch (structure) {
      case "ptd" -> new Garage(0, 0);
      case "maxlimitgtg" -> maximum();
      case "gtg", "fixedlimitgtg" -> measured(summary, center, radiusKm);
      default -> throw new IllegalArgumentException("Unknown local billing structure: " + structure);
    };
    long km = elapsed(summary.getTripStartKmOdo(), summary.getTripEndKmOdo()) + garage.km();
    long millis = elapsed(summary.getTripStartTime(), summary.getTripEndTime()) + garage.millis();
    long extraMillis = Math.max(0, millis - units(packageHr) * HOUR);
    return new Usage(km, millis, Math.max(0, km - units(packageKm)),
        BigDecimal.valueOf(extraMillis).divide(BigDecimal.valueOf(HOUR), 2, RoundingMode.HALF_UP));
  }

  private Garage maximum() {
    return new Garage(units(maxKm), units(maxHr) * HOUR);
  }

  private Garage measured(TripSummary s, DispatchCenter center, double radiusKm) {
    double km = center == null ? Double.NaN : distance(center.getLatitude(), center.getLongitude(), s);
    if (!(km <= radiusKm)) {
      double captured = distance(s.getDispatchLat(), s.getDispatchLng(), s);
      if (captured <= radiusKm) {
        km = captured;
      } else if (km > radiusKm || captured > radiusKm) {
        return maximum();
      } else {
        km = 0; // Missing coordinates do not establish an out-of-city dispatch.
      }
    }
    return new Garage(limit((long) Math.ceil(km), minKm, maxKm, 1),
        limit(elapsed(s.getGarageStartTime(), s.getTripStartTime()), minHr, maxHr, HOUR));
  }

  private static long elapsed(Long start, Long end) {
    return start == null || end == null ? 0 : Math.max(0, end - start);
  }

  private static long units(Integer value) {
    return value == null ? 0 : Math.max(0, value);
  }

  private static long limit(long actual, Integer min, Integer max, long unit) {
    long allowed = Math.max(actual, units(min) * unit);
    return max == null ? allowed : Math.min(allowed, units(max) * unit);
  }

  private static boolean valid(Double lat, Double lng) {
    return lat != null && lng != null && Math.abs(lat) <= 90 && Math.abs(lng) <= 180
        && (lat != 0 || lng != 0);
  }

  private static double distance(Double lat, Double lng, TripSummary s) {
    Double pickupLat = s.getTripStartLat();
    Double pickupLng = s.getTripStartLng();
    if (!valid(lat, lng) || !valid(pickupLat, pickupLng)) return Double.NaN;
    double a = Math.sin(Math.toRadians(pickupLat - lat) / 2);
    double b = Math.sin(Math.toRadians(pickupLng - lng) / 2);
    double h = a * a + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(pickupLat)) * b * b;
    return 2 * 6371.0088 * Math.asin(Math.sqrt(Math.min(1, h)));
  }
}
