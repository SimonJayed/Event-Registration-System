package com.cubetech.eventregistration.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationService;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.registration.dto.RegistrationRequest;
import com.cubetech.eventregistration.staff.StaffEventService;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import com.cubetech.eventregistration.ticket.TicketService;
import com.cubetech.eventregistration.ticket.dto.TicketLookupRequest;
import com.cubetech.eventregistration.ticket.dto.TicketResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

@SpringBootTest
@TestPropertySource(properties = {
		"app.mail.enabled=true",
		"app.mail.api-token=test-integration-token",
		"app.mail.sender-email=no-reply@avante.test",
		"app.mail.sender-name=avante",
		"app.mail.sandbox=true",
		"app.mail.inbox-id=99999",
		"app.mail.frontend-base-url=https://avante.example"
})
class Level3EmailNotificationIntegrationTests {

	private static final String SANDBOX_URL = "https://sandbox.api.mailtrap.io/api/send/99999";

	@TestConfiguration
	static class MockMailtrapConfig {

		private final RestClient.Builder builder = RestClient.builder();
		private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

		@Bean
		MockRestServiceServer mailtrapMockServer() {
			return server;
		}

		@Bean
		@Primary
		RestClient.Builder primaryRestClientBuilder() {
			return builder;
		}
	}

	@Autowired
	private RegistrationService registrationService;

	@Autowired
	private TicketService ticketService;

	@Autowired
	private StaffEventService staffEventService;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private RegistrationRepository registrationRepository;

	@Autowired
	private StaffUserRepository staffUserRepository;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private MockRestServiceServer mockServer;

	private Long createdEventId;
	private Long createdStaffId;

	@BeforeEach
	void resetMockServer() {
		mockServer.reset();
	}

	@AfterEach
	void cleanup() {
		SecurityContextHolder.clearContext();
		if (createdStaffId != null) {
			jdbcTemplate.update("DELETE FROM audit_logs WHERE staff_user_id = ?", createdStaffId);
		}
		if (createdEventId != null) {
			jdbcTemplate.update("DELETE FROM registrations WHERE event_id = ?", createdEventId);
			eventRepository.deleteById(createdEventId);
		}
		if (createdStaffId != null) {
			staffUserRepository.deleteById(createdStaffId);
		}
		createdEventId = null;
		createdStaffId = null;
	}

	@Test
	void sendsNotificationsForConfirmedWaitlistedPromotionAndBothCancellationsWithoutSecrets() {
		List<String> capturedBodies = new ArrayList<>();
		for (int i = 0; i < 7; i++) {
			mockServer.expect(requestTo(SANDBOX_URL))
					.andExpect(method(HttpMethod.POST))
					.andExpect(header("Authorization", "Bearer test-integration-token"))
					.andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
					.andExpect(request -> capturedBodies.add(((MockClientHttpRequest) request).getBodyAsString()))
					.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));
		}

		String staffUsername = "m25.org." + UUID.randomUUID();
		StaffUser organizer = staffUserRepository.saveAndFlush(new StaffUser(
				"M25 Organizer",
				staffUsername,
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));
		createdStaffId = organizer.getId();

		Event event = createPublishedEvent(1);

		// 1. Confirmed registration
		TicketResponse confirmed = registrationService.register(
				event.getId(),
				new RegistrationRequest("Confirmed User", "CONFIRMED.User@example.test", "09171111111"));

		// 2. Waitlisted registration
		TicketResponse waiterOne = registrationService.joinWaitlist(
				event.getId(),
				new RegistrationRequest("Waiter One", "waiter.one@example.test", "09172222222"));

		// 3. Second waitlisted registration
		TicketResponse waiterTwo = registrationService.joinWaitlist(
				event.getId(),
				new RegistrationRequest("Waiter Two", "waiter.two@example.test", "09173333333"));

		// 4. Attendee cancellation (frees slot -> auto-promotes waiterOne)
		ticketService.cancel(new TicketLookupRequest(confirmed.ticketCode(), "confirmed.user@example.test", null));

		// 5. Staff cancellation on waiterOne (now confirmed) and manual promotion of waiterTwo
		SecurityContextHolder.getContext().setAuthentication(
				UsernamePasswordAuthenticationToken.authenticated(staffUsername, "n/a", List.of()));
		Long waiterOneId = registrationRepository.findByTicketCode(waiterOne.ticketCode()).orElseThrow().getId();
		staffEventService.cancelRegistration(event.getId(), waiterOneId);
		staffEventService.promoteNextWaitlisted(event.getId());

		mockServer.verify();
		assertEquals(7, capturedBodies.size());

		for (String body : capturedBodies) {
			assertFalse(body.contains(confirmed.ticketCode()));
			assertFalse(body.contains(waiterOne.ticketCode()));
			assertFalse(body.contains(waiterTwo.ticketCode()));
			assertFalse(body.contains("0917"));
		}

		assertTrue(capturedBodies.get(0).contains("confirmed.user@example.test"));
		assertTrue(capturedBodies.get(0).contains("You're registered!"));
		assertTrue(capturedBodies.get(0).contains("https://avante.example/tickets/lookup"));
		assertTrue(capturedBodies.get(1).contains("waiter.one@example.test"));
		assertTrue(capturedBodies.get(1).contains("#1"));
		assertTrue(capturedBodies.get(2).contains("waiter.two@example.test"));
		assertTrue(capturedBodies.get(2).contains("#2"));
		assertTrue(capturedBodies.get(3).contains("Registration cancelled."));
		assertTrue(capturedBodies.get(4).contains("Your spot is confirmed!"));
		assertTrue(capturedBodies.get(5).contains("Your registration was cancelled."));
		assertTrue(capturedBodies.get(6).contains("Your spot is confirmed!"));
	}

	@Test
	void doesNotSendBeforeCommitOrOnRollbackOrFailedOperation() {
		Event event = createPublishedEvent(1);

		assertThrows(RuntimeException.class, () -> transactionTemplate.executeWithoutResult(status -> {
			registrationService.register(
					event.getId(),
					new RegistrationRequest("Rollback Attendee", "rollback.mail@example.test", "09174444444"));
			mockServer.verify();
			throw new RuntimeException("Force rollback");
		}));
		mockServer.verify();

		mockServer.expect(requestTo(SANDBOX_URL))
				.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));
		registrationService.register(
				event.getId(),
				new RegistrationRequest("First Attendee", "first.mail@example.test", "09175555555"));
		mockServer.verify();
		mockServer.reset();

		assertThrows(ApiException.class, () -> registrationService.register(
				event.getId(),
				new RegistrationRequest("Rejected Attendee", "rejected.mail@example.test", "09176666666")));
		mockServer.verify();
	}

	@Test
	void mailDeliveryFailureDoesNotRollBackCommittedRegistration() {
		Event event = createPublishedEvent(2);
		mockServer.expect(requestTo(SANDBOX_URL)).andRespond(withServerError());

		TicketResponse ticket = registrationService.register(
				event.getId(),
				new RegistrationRequest("Resilient User", "resilient@example.test", "09177777777"));

		mockServer.verify();
		Registration persisted = registrationRepository.findByTicketCode(ticket.ticketCode()).orElseThrow();
		assertEquals(RegistrationStatus.CONFIRMED, persisted.getStatus());
	}

	private Event createPublishedEvent(int capacity) {
		Instant start = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);
		Event event = eventRepository.saveAndFlush(new Event(
				"M25 Mail Event " + UUID.randomUUID(),
				"Email notification test event",
				"Cebu IT Park",
				start,
				start.plus(2, ChronoUnit.HOURS),
				capacity,
				EventStatus.PUBLISHED));
		createdEventId = event.getId();
		return event;
	}
}
