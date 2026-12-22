package com.example.trip_sheet_backend.services.TripService;

import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.services.EmailService;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
@RequiredArgsConstructor
@Slf4j
public class TripMailService {
    private final ApplicationEventPublisher events;
    private final EmailService email;
    private final TripRepository trips;
    private final JdbcTemplate jdbc;
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd MMM uuuu HH:mm z", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Kolkata"));
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);

    public enum Notice {
        CONFIRMED("Booking confirmed"), ASSIGNED("Driver and vehicle assignment"),
        UPDATED("Trip updated"), CANCELLED("Trip cancelled"), STARTED("Trip started"),
        COMPLETED("Trip completed"), INVOICE("Trip invoice"), REMINDER("Trip reminder"),
        SOS("Trip SOS access"), FEEDBACK("Trip feedback request");
        final String title;
        Notice(String title) { this.title = title; }
    }

    record Mailing(List<String> addresses, String subject, String body, String calendar) {}

    public void sendDispatchOtps(Trip trip) {
        if (trip.getPassengers() == null || trip.getStartOtp() == null || trip.getEndOtp() == null) return;
        List<String> passengers = trip.getPassengers().stream()
                .filter(Objects::nonNull)
                .map(PeopleTenant::getEmail)
                .filter(address -> address != null && !address.isBlank())
                .map(String::trim)
                .toList();
        if (passengers.isEmpty()) return;

        String subject = "Driver dispatched - " + tripCode(trip);
        String body = subject + "\n\nStart OTP: " + trip.getStartOtp()
                + "\nShare this code with your driver only when you are ready to start the trip."
                + "\n\nEnd OTP: " + trip.getEndOtp()
                + "\nShare this code only after reaching your destination.\n\nTrip Sheet Team";
        events.publishEvent(new Mailing(passengers, subject, body, null));
    }

    private static String tripCode(Trip trip) {
        return Objects.toString(trip.getTripCode(), String.valueOf(trip.getId())).replaceAll("[\\r\\n]", "");
    }

    public void invoice(Invoice invoice) {
        PurchaseOrder order = invoice.getPurchaseOrder();
        if (order == null || order.getTripSummary() == null) return;
        Trip trip = order.getTripSummary().getTripId();
        if (trip == null) return;
        String details = "\nInvoice number: " + invoice.getInvoiceNumber()
                + "\nInvoice date: " + display(invoice.getInvoiceDate())
                + "\nDue date: " + display(invoice.getDueDate())
                + "\nTotal: " + Objects.toString(order.getCurrencyCode(), "") + " " + order.getTotalAmount();
        publish(trip, Notice.INVOICE, details);
    }

    public void notifyTrip(Trip trip, Notice notice) {
        publish(trip, notice, "");
    }

    private void publish(Trip trip, Notice notice, String details) {
        // Personal action links are delivered separately by the SOS and feedback services.
        boolean tenantOnly = notice == Notice.SOS || notice == Notice.FEEDBACK;
        List<String> addresses = new ArrayList<>();
        Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (trip.getPassengers() != null) {
            for (PeopleTenant passenger : trip.getPassengers()) {
                if (passenger == null || passenger.getEmail() == null || passenger.getEmail().isBlank()) continue;
                String address = passenger.getEmail().trim();
                if (!tenantOnly) addresses.add(address);
                seen.add(address);
            }
        }
        for (Tenant tenant : new Tenant[]{trip.getVendor(), trip.getOrganisation(), trip.getTenant()}) {
            if (tenant == null || tenant.getContactEmail() == null) continue;
            String address = tenant.getContactEmail().trim();
            if (!address.isBlank() && seen.add(address)) addresses.add(address);
        }
        if (addresses.isEmpty()) return;
        Long pickup = TripAttentionService.pickupEpochSeconds(trip);
        String code = tripCode(trip);
        String subject = notice.title + " - " + code;
        String body = subject + "\nScheduled pickup: " + display(pickup)
                + (trip.getCity() == null ? "" : "\nCity: " + trip.getCity());
        if (notice != Notice.CANCELLED) {
            body += "\nDriver: " + (trip.getDriver() == null ? "Unassigned" : trip.getDriver().getFullName())
                    + "\nVehicle: " + (trip.getVehicle() == null ? "Unassigned" : trip.getVehicle().getVehicleNumber());
        }
        if (notice == Notice.COMPLETED && trip.getTripSummary() != null) {
            TripSummary summary = trip.getTripSummary();
            body += "\nStarted: " + display(summary.getTripStartTime()) + "\nEnded: " + display(summary.getTripEndTime());
            if (summary.getTripDistance() != null) body += "\nDistance (km): " + summary.getTripDistance();
        }
        if (notice == Notice.SOS) body += "\nPassengers receive personal emergency links by email.";
        if (notice == Notice.FEEDBACK) body += "\nPassengers receive individual feedback links by email.";
        String calendar = null;
        if ((notice == Notice.CONFIRMED || notice == Notice.UPDATED) && pickup != null) {
            calendar = calendar(trip.getId(), code, pickup);
            body += "\nImport the attached calendar event to add your pickup and a 30-minute reminder.";
        }
        events.publishEvent(new Mailing(addresses, subject, body + details + "\n\nTrip Sheet Team", calendar));
    }

    private static String display(Long epoch) {
        if (epoch == null) return "Unavailable";
        return DISPLAY.format(epoch > 100000000000L ? Instant.ofEpochMilli(epoch) : Instant.ofEpochSecond(epoch));
    }

    static String calendar(UUID id, String code, long pickup) {
        String title = code.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;");
        return String.join("\r\n", "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Trip Sheet//Trips//EN",
                "BEGIN:VEVENT", "UID:" + id + "@tripsheet", "DTSTAMP:" + UTC.format(Instant.now()),
                "DTSTART:" + UTC.format(Instant.ofEpochSecond(pickup)), "DURATION:PT1H",
                "SUMMARY:Trip pickup " + title, "BEGIN:VALARM", "TRIGGER:-PT30M", "ACTION:DISPLAY",
                "DESCRIPTION:Trip pickup in 30 minutes", "END:VALARM", "END:VEVENT", "END:VCALENDAR", "");
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    public void deliver(Mailing mailing) {
        for (String address : mailing.addresses()) {
            try {
                email.sendTripMail(address, mailing.subject(), mailing.body(), mailing.calendar());
            } catch (RuntimeException ex) {
                log.warn("Failed to send {} ({})", mailing.subject(), ex.getClass().getSimpleName());
            }
        }
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void reminders() {
        long now = Instant.now().getEpochSecond();
        long until = now + 1800;
        for (Trip trip : trips.findReminderCandidates(now - 86400, until + 86400, List.of(
                Trip.TripStatus.CREATED, Trip.TripStatus.CONFIRMED, Trip.TripStatus.ALLOTTED,
                Trip.TripStatus.REALLOCATED, Trip.TripStatus.DRIVER_ACCEPTED, Trip.TripStatus.DISPATCHED))) {
            Long pickup = TripAttentionService.pickupEpochSeconds(trip);
            if (pickup == null || pickup <= now || pickup > until) continue;
            if (jdbc.update("INSERT IGNORE INTO trip_mail_reminders (trip_id, pickup_epoch) VALUES (?, ?)",
                    trip.getId().toString(), pickup) == 1) {
                notifyTrip(trip, Notice.REMINDER);
            }
        }
    }
}
