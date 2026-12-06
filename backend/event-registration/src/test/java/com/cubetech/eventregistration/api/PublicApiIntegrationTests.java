package com.cubetech.eventregistration.api;

import static org.hamcrest.Matchers.endsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationService;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.registration.dto.RegistrationRequest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PublicApiIntegrationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private RegistrationRepository registrationRepository;

	@Autowired
	private RegistrationService registrationService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void listsPublicLifecyclesExcludesDraftsAndBlocksPostStartRegistration() throws Exception {
		Event upcoming = createEvent(EventStatus.PUBLISHED, 10);
		Event draft = createEvent(EventStatus.DRAFT, 10);
		Event ongoing = createEvent(
				EventStatus.PUBLISHED,
				10,
				Instant.now().minusSeconds(600));
		Event pastPublished = createEvent(EventStatus.PUBLISHED, 10, Instant.parse("2020-01-01T10:00:00Z"));
		Event closed = createEvent(EventStatus.CLOSED, 10);
		Event pastClosed = createEvent(EventStatus.CLOSED, 10, Instant.parse("2020-01-01T10:00:00Z"));

		mockMvc.perform(get("/api/events"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.title == '%s')].lifecycle", upcoming.getTitle()).value("UPCOMING"))
				.andExpect(jsonPath("$[?(@.title == '%s')].lifecycle", ongoing.getTitle()).value("ONGOING"))
				.andExpect(jsonPath("$[?(@.title == '%s')].lifecycle", pastPublished.getTitle()).value("ENDED"))
				.andExpect(jsonPath("$[?(@.title == '%s')].lifecycle", closed.getTitle()).value("CLOSED"))
				.andExpect(jsonPath("$[?(@.title == '%s')].lifecycle", pastClosed.getTitle()).value("ENDED"))
				.andExpect(jsonPath("$[?(@.title == '%s')]", draft.getTitle()).doesNotExist());

		mockMvc.perform(get("/api/events/{eventId}", upcoming.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(upcoming.getId()))
				.andExpect(jsonPath("$.lifecycle").value("UPCOMING"))
				.andExpect(jsonPath("$.description").exists())
				.andExpect(jsonPath("$.registeredCount").value(0))
				.andExpect(jsonPath("$.spotsLeft").value(10))
				.andExpect(jsonPath("$.startsAt", endsWith("+08:00")));

		mockMvc.perform(get("/api/events/{eventId}", pastPublished.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lifecycle").value("ENDED"));

		mockMvc.perform(get("/api/events/{eventId}", draft.getId()))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/events/{eventId}", Long.MAX_VALUE))
				.andExpect(status().isNotFound());

		for (Event blocked : new Event[] { ongoing, pastPublished }) {
			String payload = objectMapper.writeValueAsString(Map.of(
					"fullName", "Late Attendee",
					"email", "late." + UUID.randomUUID() + "@example.test",
					"mobile", "09171234567"));
			mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", blocked.getId())
							.contentType(MediaType.APPLICATION_JSON)
							.content(payload))
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.error").value("EVENT_ALREADY_STARTED"));

			mockMvc.perform(postWithCsrf("/api/events/{eventId}/waitlist", blocked.getId())
							.contentType(MediaType.APPLICATION_JSON)
							.content(payload))
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.error").value("EVENT_ALREADY_STARTED"));
		}

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", draft.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Jane Doe",
								"email", "jane@example.test",
								"mobile", "09171234567"))))
				.andExpect(status().isNotFound());
	}

	@Test
	void registrationNormalizesEmailAndRejectsDuplicate() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 10);
		Map<String, String> request = Map.of(
				"fullName", "  Jane Doe  ",
				"email", "  JANE.DOE@example.test  ",
				"mobile", "09171234567");

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.ticketCode").isNotEmpty())
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.attendee.fullName").value("Jane Doe"))
				.andExpect(jsonPath("$.attendee.email").value("jane.doe@example.test"))
				.andExpect(jsonPath("$.attendee.mobile").value("09171234567"))
				.andExpect(jsonPath("$.event.title").value(event.getTitle()))
				.andExpect(jsonPath("$.qrCodeImage").doesNotExist())
				.andExpect(jsonPath("$.attendee.id").doesNotExist());

		Map<String, String> duplicateRequest = Map.of(
				"fullName", "Jane Doe Again",
				"email", "jane.doe@example.test",
				"mobile", "09171234568");
		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(duplicateRequest)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("DUPLICATE_REGISTRATION"));
	}

	@Test
	void rejectsClientSuppliedRegistrationState() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 10);

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Jane Doe",
								"email", "jane@example.test",
								"mobile", "09171234567",
								"status", "CHECKED_IN",
								"ticketCode", "CLIENT-SUPPLIED",
								"registeredAt", "2026-11-27T12:00:00Z",
								"checkedInAt", "2026-11-27T12:30:00Z",
								"checkedInBy", 1))))
				.andExpect(status().isBadRequest());
	}

	@Test
	void rejectsInvalidEmailAndMobile() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 10);

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Jane Doe",
								"email", "not-an-email",
								"mobile", "09171234567"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.email").exists());

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Jane Doe",
								"email", "jane@example.test",
								"mobile", "0917123456"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.mobile").exists());
	}

	@Test
	void rejectsBlankAndOverlongFullNames() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 10);

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "   ",
								"email", "blank.name@example.test",
								"mobile", "09171234567"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.fullName").exists());

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "A".repeat(151),
								"email", "long.name@example.test",
								"mobile", "09171234568"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.fullName").exists());
	}

	@Test
	void rejectsRegistrationWhenEventIsFull() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 1);
		registrationRepository.save(new Registration(
				event, "Existing Attendee", "existing@example.test", "09171234567", "EXISTING-TICKET"));

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Another Attendee",
								"email", "another@example.test",
								"mobile", "09171234568"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("EVENT_FULL"));
	}

	@Test
	void checkedInRegistrationStillConsumesEventCapacity() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 1);
		Registration registration = registrationRepository.save(new Registration(
				event, "Checked In Attendee", "checked.in@example.test", "09171234567", "CHECKED-IN-TICKET"));
		Long staffUserId = jdbcTemplate.queryForObject(
				"SELECT id FROM staff_users WHERE username = ?",
				Long.class,
				"demo.staff");
		jdbcTemplate.update(
				"UPDATE registrations SET status = ?, checked_in_at = NOW(), checked_in_by = ? WHERE id = ?",
				RegistrationStatus.CHECKED_IN.name(),
				staffUserId,
				registration.getId());

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Another Attendee",
								"email", "another.attendee@example.test",
								"mobile", "09171234568"))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("EVENT_FULL"));
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void concurrentRegistrationsForLastSeatAllowOnlyOneToSucceed() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 2);
		registrationRepository.save(new Registration(
				event, "Existing Attendee", "existing.concurrent@example.test", "09171234567",
				"EXISTING-CONCURRENT-TICKET"));

		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);

		try {
			Future<Boolean> firstRegistration = executor.submit(() -> attemptConcurrentRegistration(
					event.getId(),
					new RegistrationRequest("Concurrent Attendee One", "one.concurrent@example.test", "09171234568"),
					ready,
					start));
			Future<Boolean> secondRegistration = executor.submit(() -> attemptConcurrentRegistration(
					event.getId(),
					new RegistrationRequest("Concurrent Attendee Two", "two.concurrent@example.test", "09171234569"),
					ready,
					start));

			assertTrue(ready.await(5, TimeUnit.SECONDS));
			start.countDown();
			assertNotEquals(
					firstRegistration.get(15, TimeUnit.SECONDS),
					secondRegistration.get(15, TimeUnit.SECONDS));
			assertEquals(2L, registrationRepository.countByEvent_Id(event.getId()));
		} finally {
			start.countDown();
			executor.shutdownNow();
			assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS));
			registrationRepository.deleteAll(
					registrationRepository.findAllByEvent_IdOrderByRegisteredAtDesc(event.getId()));
			eventRepository.delete(event);
		}
	}

	@Test
	void looksUpTicketsByEmailOrMobileAndKeepsMismatchGeneric() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 10);
		Registration registration = registrationRepository.save(new Registration(
				event, "Ticket Owner", "owner@example.test", "09171234567", "LOOKUP-TICKET"));

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", registration.getTicketCode(),
								"email", " OWNER@EXAMPLE.TEST "))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.attendee.fullName").value("Ticket Owner"))
				.andExpect(jsonPath("$.attendee.email").value("owner@example.test"))
				.andExpect(jsonPath("$.event.startsAt", endsWith("+08:00")))
				.andExpect(jsonPath("$.id").doesNotExist())
				.andExpect(jsonPath("$.event.id").doesNotExist())
				.andExpect(jsonPath("$.attendee.checkedInBy").doesNotExist());

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", registration.getTicketCode(),
								"mobile", registration.getMobile()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ticketCode").value(registration.getTicketCode()));

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", registration.getTicketCode(),
								"email", "wrong@example.test"))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ticket not found"))
				.andExpect(jsonPath("$.attendee").doesNotExist())
				.andExpect(jsonPath("$.status").doesNotExist());

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", "MISSING-TICKET",
								"email", "owner@example.test"))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Ticket not found"))
				.andExpect(jsonPath("$.attendee").doesNotExist());
	}

	@Test
	void requiresExactlyOneTicketLookupContactMethod() throws Exception {
		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", "UNKNOWN",
								"email", "one@example.test",
								"mobile", "09171234567"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.exactlyOneContactMethod").exists());

		mockMvc.perform(postWithCsrf("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", "UNKNOWN"))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.exactlyOneContactMethod").exists());
	}

	@Test
	void returnsNotFoundWhenRegisteringForMissingEvent() throws Exception {
		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", Long.MAX_VALUE)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Jane Doe",
								"email", "jane@example.test",
								"mobile", "09171234567"))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("EVENT_NOT_FOUND"));
	}

	private Event createEvent(EventStatus status, int capacity) {
		return createEvent(status, capacity, Instant.parse("2030-01-01T10:00:00Z"));
	}

	private Event createEvent(EventStatus status, int capacity, Instant startsAt) {
		return eventRepository.save(new Event(
				"API test event " + UUID.randomUUID(),
				"API test description",
				"Test venue",
				startsAt,
				startsAt.plusSeconds(3600),
				capacity,
				status));
	}

	private MockHttpServletRequestBuilder postWithCsrf(String url, Object... uriVariables) throws Exception {
		MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn();
		Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		assertNotNull(csrfCookie);
		var csrfResponse = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
		return post(url, uriVariables)
				.cookie(csrfCookie)
				.header(csrfResponse.get("headerName").asString(), csrfResponse.get("token").asString());
	}

	private boolean attemptConcurrentRegistration(
			Long eventId,
			RegistrationRequest request,
			CountDownLatch ready,
			CountDownLatch start) throws InterruptedException {
		ready.countDown();
		if (!start.await(5, TimeUnit.SECONDS)) {
			throw new IllegalStateException("Concurrent registration test did not start.");
		}

		try {
			registrationService.register(eventId, request);
			return true;
		} catch (ApiException exception) {
			assertEquals("EVENT_FULL", exception.getCode());
			return false;
		}
	}
}
