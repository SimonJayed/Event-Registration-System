package com.cubetech.eventregistration.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@TestPropertySource(properties = {
		"app.mail.enabled=true",
		"app.mail.from=no-reply@avante.test"
})
class Level3EmailNotificationIntegrationTests {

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

	@MockitoBean
	private JavaMailSender javaMailSender;

	private Long createdEventId;
	private Long createdStaffId;

	@BeforeEach
	void resetMock() {
		reset(javaMailSender);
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

		ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
		// 1 confirmed + 2 waitlisted + 1 attendee cancel + 1 auto-promote + 1 staff cancel + 1 manual promote = 7
		verify(javaMailSender, times(7)).send(captor.capture());

		List<SimpleMailMessage> messages = captor.getAllValues();
		for (SimpleMailMessage message : messages) {
			String body = message.getText();
			assertFalse(body.contains(confirmed.ticketCode()));
			assertFalse(body.contains(waiterOne.ticketCode()));
			assertFalse(body.contains(waiterTwo.ticketCode()));
			assertFalse(body.contains("0917"));
		}

		assertEquals("confirmed.user@example.test", messages.get(0).getTo()[0]);
		assertTrue(messages.get(0).getSubject().contains("Registration confirmed"));
		assertTrue(messages.get(0).getText().contains("Retrieve Ticket"));

		assertEquals("waiter.one@example.test", messages.get(1).getTo()[0]);
		assertTrue(messages.get(1).getText().contains("#1"));
		assertTrue(messages.get(1).getText().contains("confirmation is not guaranteed"));

		assertEquals("waiter.two@example.test", messages.get(2).getTo()[0]);
		assertTrue(messages.get(2).getText().contains("#2"));

		assertEquals("confirmed.user@example.test", messages.get(3).getTo()[0]);
		assertTrue(messages.get(3).getText().contains("cancelled as requested"));

		assertEquals("waiter.one@example.test", messages.get(4).getTo()[0]);
		assertTrue(messages.get(4).getSubject().contains("Spot confirmed"));

		assertEquals("waiter.one@example.test", messages.get(5).getTo()[0]);
		assertTrue(messages.get(5).getText().contains("cancelled by event staff"));

		assertEquals("waiter.two@example.test", messages.get(6).getTo()[0]);
		assertTrue(messages.get(6).getSubject().contains("Spot confirmed"));
	}

	@Test
	void doesNotSendBeforeCommitOrOnRollbackOrFailedOperation() {
		Event event = createPublishedEvent(1);

		// Before commit: mail sender is not invoked; on rollback: mail sender is never invoked.
		assertThrows(RuntimeException.class, () -> transactionTemplate.executeWithoutResult(status -> {
			registrationService.register(
					event.getId(),
					new RegistrationRequest("Rollback Attendee", "rollback.mail@example.test", "09174444444"));
			verifyNoInteractions(javaMailSender);
			throw new RuntimeException("Force rollback");
		}));
		verifyNoInteractions(javaMailSender);

		// Failed operation (register on full event without waitlist) does not notify.
		registrationService.register(
				event.getId(),
				new RegistrationRequest("First Attendee", "first.mail@example.test", "09175555555"));
		reset(javaMailSender);

		assertThrows(ApiException.class, () -> registrationService.register(
				event.getId(),
				new RegistrationRequest("Rejected Attendee", "rejected.mail@example.test", "09176666666")));
		verifyNoInteractions(javaMailSender);
	}

	@Test
	void mailDeliveryFailureDoesNotRollBackCommittedRegistration() {
		Event event = createPublishedEvent(2);
		doThrow(new MailSendException("SMTP timeout")).when(javaMailSender).send(any(SimpleMailMessage.class));

		TicketResponse ticket = registrationService.register(
				event.getId(),
				new RegistrationRequest("Resilient User", "resilient@example.test", "09177777777"));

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
