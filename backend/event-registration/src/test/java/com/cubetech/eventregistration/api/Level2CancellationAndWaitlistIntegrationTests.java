package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationService;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.registration.dto.RegistrationRequest;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import com.cubetech.eventregistration.ticket.TicketService;
import com.cubetech.eventregistration.ticket.dto.TicketLookupRequest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Level2CancellationAndWaitlistIntegrationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private RegistrationRepository registrationRepository;

	@Autowired
	private StaffUserRepository staffUserRepository;

	@Autowired
	private RegistrationService registrationService;

	@Autowired
	private TicketService ticketService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	void cancelsConfirmedRegistrationWhenNoOneIsWaitlistedAndAllowsReRegistration() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 2);
		String ticketCode = registerAndReturnTicketCode(event.getId(), "cancel.me@example.test", "09171234567");

		mockMvc.perform(postWithCsrf("/api/tickets/cancel")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", ticketCode,
								"email", "CANCEL.ME@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ticketCode").value(ticketCode))
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		mockMvc.perform(postWithCsrf("/api/tickets/cancel")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", ticketCode,
								"email", "cancel.me@example.test"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("ALREADY_CANCELLED"));

		mockMvc.perform(get("/api/events/{eventId}", event.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.registeredCount").value(0))
				.andExpect(jsonPath("$.spotsLeft").value(2));

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Re-registered Attendee",
								"email", "cancel.me@example.test",
								"mobile", "09171234567"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("CONFIRMED"));
	}

	@Test
	void rejectsCancellationForCheckedInOrMismatchedTicket() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 5);
		StaffUser staff = staffUserRepository.saveAndFlush(new StaffUser(
				"M9 Staff",
				"m9.staff." + UUID.randomUUID(),
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));
		Registration registration = registrationRepository.saveAndFlush(new Registration(
				event,
				"Checked In User",
				"checkedin.cancel@example.test",
				"09171234567",
				"M9-CHECKED-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));
		registration.checkIn(Instant.now().truncatedTo(ChronoUnit.MICROS), staff);
		registrationRepository.saveAndFlush(registration);

		mockMvc.perform(postWithCsrf("/api/tickets/cancel")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", registration.getTicketCode(),
								"email", "wrong@example.test"))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ticket not found"));

		mockMvc.perform(postWithCsrf("/api/tickets/cancel")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", registration.getTicketCode(),
								"mobile", "09171234567"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("CANNOT_CANCEL_CHECKED_IN"));
	}

	@Test
	void waitlistFlowDoesNotConsumeCapacityAndPromotesEarliestWaiterFifo() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 1);
		String confirmedCode = registerAndReturnTicketCode(event.getId(), "first.confirmed@example.test", "09171234567");

		String firstWaiterCode = joinWaitlistAndReturnTicketCode(event.getId(), "waiter.one@example.test", "09171234568");
		String secondWaiterCode = joinWaitlistAndReturnTicketCode(event.getId(), "waiter.two@example.test", "09171234569");

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/waitlist", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Duplicate Waiter",
								"email", "waiter.one@example.test",
								"mobile", "09171234568"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("DUPLICATE_REGISTRATION"));

		mockMvc.perform(get("/api/events/{eventId}", event.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.registeredCount").value(1))
				.andExpect(jsonPath("$.spotsLeft").value(0));

		// Cancelling a waitlisted registration must not promote another waiter.
		mockMvc.perform(postWithCsrf("/api/tickets/cancel")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", secondWaiterCode,
								"email", "waiter.two@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		// Re-add a waiter with identical registered_at to verify id tie-breaking;
		// firstWaiterCode has a lower id and must be promoted before tiedWaiterCode.
		String tiedWaiterCode = joinWaitlistAndReturnTicketCode(event.getId(), "waiter.tied@example.test", "09171234570");
		Timestamp sharedTimestamp = Timestamp.from(Instant.now().truncatedTo(ChronoUnit.MICROS));
		jdbcTemplate.update(
				"UPDATE registrations SET registered_at = ? WHERE ticket_code IN (?, ?)",
				sharedTimestamp,
				firstWaiterCode,
				tiedWaiterCode);

		mockMvc.perform(postWithCsrf("/api/tickets/cancel")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", confirmedCode,
								"email", "first.confirmed@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		assertEquals(
				RegistrationStatus.CONFIRMED,
				registrationRepository.findByTicketCode(firstWaiterCode).orElseThrow().getStatus());
		assertEquals(
				RegistrationStatus.WAITLISTED,
				registrationRepository.findByTicketCode(tiedWaiterCode).orElseThrow().getStatus());
		assertEquals(
				RegistrationStatus.CANCELLED,
				registrationRepository.findByTicketCode(secondWaiterCode).orElseThrow().getStatus());
	}

	@Test
	void waitlistPositionReflectsFifoOrderingExclusionsAndRecalculation() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 1);
		String confirmedCode = registerAndReturnTicketCode(event.getId(), "pos.confirmed@example.test", "09171234560");

		// First and second waitlist joiners get positions 1 and 2.
		mockMvc.perform(postWithCsrf("/api/events/{eventId}/waitlist", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Waiter One",
								"email", "pos.w1@example.test",
								"mobile", "09171234561"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("WAITLISTED"))
				.andExpect(jsonPath("$.waitlistPosition").value(1));

		MvcResult w2Result = mockMvc.perform(postWithCsrf("/api/events/{eventId}/waitlist", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Waiter Two",
								"email", "pos.w2@example.test",
								"mobile", "09171234562"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("WAITLISTED"))
				.andExpect(jsonPath("$.waitlistPosition").value(2))
				.andReturn();
		String w2Code = objectMapper.readTree(w2Result.getResponse().getContentAsString()).get("ticketCode").asString();

		MvcResult w3Result = mockMvc.perform(postWithCsrf("/api/events/{eventId}/waitlist", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Waiter Three",
								"email", "pos.w3@example.test",
								"mobile", "09171234563"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.waitlistPosition").value(3))
				.andReturn();
		String w3Code = objectMapper.readTree(w3Result.getResponse().getContentAsString()).get("ticketCode").asString();

		String w1Code = registrationRepository.findFirstByEvent_IdAndStatusOrderByRegisteredAtAscIdAsc(
				event.getId(), RegistrationStatus.WAITLISTED).orElseThrow().getTicketCode();

		// Force identical timestamps on w1, w2, w3 to verify id tie-breaking.
		Timestamp shared = Timestamp.from(Instant.now().truncatedTo(ChronoUnit.MICROS));
		jdbcTemplate.update(
				"UPDATE registrations SET registered_at = ? WHERE ticket_code IN (?, ?, ?)",
				shared, w1Code, w2Code, w3Code);
		entityManager.clear();

		// Lookup returns position for WAITLISTED and null for CONFIRMED.
		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", w2Code,
								"email", "pos.w2@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.waitlistPosition").value(2));

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", confirmedCode,
								"email", "pos.confirmed@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.waitlistPosition").doesNotExist());

		// Cancelling w1 shifts w2 -> #1 and w3 -> #2; cancelled w1 has null position.
		mockMvc.perform(postWithCsrf("/api/tickets/cancel")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", w1Code,
								"email", "pos.w1@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"))
				.andExpect(jsonPath("$.waitlistPosition").doesNotExist());

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", w2Code,
								"email", "pos.w2@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.waitlistPosition").value(1));

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", w3Code,
								"email", "pos.w3@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.waitlistPosition").value(2));

		// Cancelling the confirmed ticket promotes w2 (now #1) to CONFIRMED and shifts w3 -> #1.
		mockMvc.perform(postWithCsrf("/api/tickets/cancel")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", confirmedCode,
								"email", "pos.confirmed@example.test"))))
				.andExpect(status().isOk());

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", w2Code,
								"email", "pos.w2@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.waitlistPosition").doesNotExist());

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", w3Code,
								"email", "pos.w3@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.waitlistPosition").value(1));
	}

	@Test
	void closedEventRejectsNewRegistrationsAndWaitlistRequests() throws Exception {
		Event closed = createEvent(EventStatus.CLOSED, 10);

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", closed.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Late Attendee",
								"email", "late@example.test",
								"mobile", "09171234567"))))
				.andExpect(status().isNotFound());

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/waitlist", closed.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Late Waiter",
								"email", "late.wait@example.test",
								"mobile", "09171234568"))))
				.andExpect(status().isNotFound());
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void concurrentCancellationAndRegistrationNeverExceedsCapacity() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 1);
		var initialTicket = registrationService.register(
				event.getId(),
				new RegistrationRequest("Initial Attendee", "initial.concurrent@example.test", "09171234567"));

		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);

		try {
			Future<RegistrationStatus> cancelFuture = executor.submit(() -> {
				ready.countDown();
				start.await(5, TimeUnit.SECONDS);
				return ticketService.cancel(
						new TicketLookupRequest(initialTicket.ticketCode(), "initial.concurrent@example.test", null))
						.status();
			});
			Future<RegistrationStatus> registerFuture = executor.submit(() -> {
				ready.countDown();
				start.await(5, TimeUnit.SECONDS);
				return registrationService.joinWaitlist(
						event.getId(),
						new RegistrationRequest("Racer Attendee", "racer.concurrent@example.test", "09171234568"))
						.status();
			});

			assertTrue(ready.await(5, TimeUnit.SECONDS));
			start.countDown();

			assertEquals(RegistrationStatus.CANCELLED, cancelFuture.get(15, TimeUnit.SECONDS));
			RegistrationStatus racerStatus = registerFuture.get(15, TimeUnit.SECONDS);
			assertTrue(racerStatus == RegistrationStatus.CONFIRMED || racerStatus == RegistrationStatus.WAITLISTED);

			long capacityCount = registrationRepository.countByEvent_IdAndStatusIn(
					event.getId(),
					RegistrationStatus.CAPACITY_STATUSES);
			assertTrue(capacityCount <= 1);
		} finally {
			start.countDown();
			executor.shutdownNow();
			assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS));
			registrationRepository.deleteAll(
					registrationRepository.findAllByEvent_IdOrderByRegisteredAtDesc(event.getId()));
			eventRepository.delete(event);
		}
	}

	private Event createEvent(EventStatus status, int capacity) {
		return eventRepository.saveAndFlush(new Event(
				"M9/M10 Event " + UUID.randomUUID(),
				"M9/M10 test event",
				"Test Venue",
				Instant.now().plus(2, ChronoUnit.DAYS),
				Instant.now().plus(2, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS),
				capacity,
				status));
	}

	private String registerAndReturnTicketCode(Long eventId, String email, String mobile) throws Exception {
		MvcResult result = mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", eventId)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Test Attendee",
								"email", email,
								"mobile", mobile))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString()).get("ticketCode").asString();
	}

	private String joinWaitlistAndReturnTicketCode(Long eventId, String email, String mobile) throws Exception {
		MvcResult result = mockMvc.perform(postWithCsrf("/api/events/{eventId}/waitlist", eventId)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Waitlist Attendee",
								"email", email,
								"mobile", mobile))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("WAITLISTED"))
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString()).get("ticketCode").asString();
	}

	private MockHttpServletRequestBuilder postWithCsrf(String urlTemplate, Object... uriVariables) throws Exception {
		MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn();
		var csrfPayload = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
		Cookie xsrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		return post(urlTemplate, uriVariables)
				.cookie(xsrfCookie)
				.header(csrfPayload.get("headerName").asString(), csrfPayload.get("token").asString());
	}
}
