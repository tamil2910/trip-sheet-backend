package com.example.trip_sheet_backend.services.TripService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.trip_sheet_backend.models.*;
import com.example.trip_sheet_backend.repositories.TripRepository;
import com.example.trip_sheet_backend.services.EmailService;
import com.example.trip_sheet_backend.services.TripService.TripMailService.Mailing;
import com.example.trip_sheet_backend.services.TripService.TripMailService.Notice;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class TripMailServiceTest {
    final List<Object> events = new ArrayList<>();
    final TripRepository trips = mock(TripRepository.class);
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final EmailService email = mock(EmailService.class);
    final TripMailService service = new TripMailService(events::add, email, trips, jdbc);

    Trip trip() {
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setTripCode("TS-10");
        trip.setPickupTime(Instant.parse("2027-01-01T04:30:00Z").getEpochSecond());
        Tenant vendor = mock(Tenant.class);
        Tenant org = mock(Tenant.class);
        when(vendor.getContactEmail()).thenReturn("vendor@example.com");
        when(org.getContactEmail()).thenReturn("org@example.com");
        trip.setTenant(org);
        trip.setVendor(vendor);
        trip.setOrganisation(org);
        PeopleTenant a = mock(PeopleTenant.class);
        PeopleTenant b = mock(PeopleTenant.class);
        when(a.getEmail()).thenReturn("a@example.com");
        when(b.getEmail()).thenReturn("b@example.com");
        trip.setPassengers(List.of(a, b, mock(PeopleTenant.class)));
        return trip;
    }

    @Test void confirmationIncludesImportableEventAndSendsIndividuallyDespiteFailure() {
        Trip trip = trip();
        service.notifyTrip(trip, Notice.CONFIRMED);
        Mailing mail = (Mailing) events.getFirst();
        assertEquals(List.of("a@example.com", "b@example.com", "vendor@example.com", "org@example.com"), mail.addresses());
        assertTrue(mail.calendar().contains("DTSTART:20270101T043000Z\r\n"));
        assertTrue(mail.calendar().contains("TRIGGER:-PT30M\r\n"));
        assertTrue(mail.calendar().contains("UID:" + trip.getId()));
        doThrow(new RuntimeException()).when(email).sendTripMail(eq("a@example.com"), any(), any(), any());
        service.deliver(mail);
        for (String address : mail.addresses()) {
            verify(email).sendTripMail(address, mail.subject(), mail.body(), mail.calendar());
        }
    }

    @Test void sendGridReceivesOneRecipientAndCalendarAttachment() {
        EmailService sender = new EmailService("test-key", "sender@example.com");
        RestTemplate client = (RestTemplate) ReflectionTestUtils.getField(sender, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(client).build();
        service.notifyTrip(trip(), Notice.CONFIRMED);
        Mailing mail = (Mailing) events.getFirst();
        String encoded = Base64.getEncoder().encodeToString(mail.calendar().getBytes(StandardCharsets.UTF_8));
        server.expect(requestTo("https://api.sendgrid.com/v3/mail/send"))
                .andExpect(jsonPath("$.personalizations.length()").value(1))
                .andExpect(jsonPath("$.personalizations[0].to.length()").value(1))
                .andExpect(jsonPath("$.personalizations[0].to[0].email").value("a@example.com"))
                .andExpect(jsonPath("$.attachments[0].filename").value("trip.ics"))
                .andExpect(jsonPath("$.attachments[0].type").value("text/calendar"))
                .andExpect(jsonPath("$.attachments[0].content").value(encoded))
                .andRespond(withSuccess());
        sender.sendTripMail("a@example.com", mail.subject(), mail.body(), mail.calendar());
        server.verify();
    }

    @Test void dispatchEmailsBothCodesOnlyToPassengers() {
        Trip trip = trip();
        trip.setStartOtp(1234L);
        trip.setEndOtp(9876L);
        service.sendDispatchOtps(trip);
        assertEquals(1, events.size());
        Mailing mail = (Mailing) events.getFirst();
        assertEquals(List.of("a@example.com", "b@example.com"), mail.addresses());
        assertTrue(mail.body().contains("Start OTP: 1234"));
        assertTrue(mail.body().contains("End OTP: 9876"));
        assertEquals("Driver dispatched - TS-10", mail.subject());
        service.deliver(mail);
        for (String address : mail.addresses()) {
            verify(email).sendTripMail(address, mail.subject(), mail.body(), null);
        }
        verifyNoMoreInteractions(email);
    }

    @Test void personalLinksRemainPrivate() {
        for (Notice notice : List.of(Notice.SOS, Notice.FEEDBACK)) {
            service.notifyTrip(trip(), notice);
            Mailing mail = (Mailing) events.getLast();
            assertEquals(List.of("vendor@example.com", "org@example.com"), mail.addresses());
            assertFalse(mail.body().contains("token="));
            assertNull(mail.calendar());
        }
    }

    @Test void reminderRequiresSuccessfulClaim() {
        Trip trip = trip();
        trip.setPickupTime(Instant.now().getEpochSecond() + 600);
        when(trips.findReminderCandidates(anyLong(), anyLong(), anyList())).thenReturn(List.of(trip));
        when(jdbc.update(anyString(), eq(trip.getId().toString()), eq(trip.getPickupTime()))).thenReturn(1, 0);
        service.reminders();
        service.reminders();
        assertEquals(1, events.size());
    }

    @Test void invoiceUsesLinkedTrip() {
        Invoice invoice = new Invoice();
        PurchaseOrder order = new PurchaseOrder();
        TripSummary summary = new TripSummary();
        summary.setTripId(trip());
        order.setTripSummary(summary);
        invoice.setPurchaseOrder(order);
        invoice.setInvoiceNumber("INV-42");
        service.invoice(invoice);
        Mailing mail = (Mailing) events.getFirst();
        assertTrue(mail.body().contains("INV-42"));
        assertEquals(4, mail.addresses().size());
    }
}
