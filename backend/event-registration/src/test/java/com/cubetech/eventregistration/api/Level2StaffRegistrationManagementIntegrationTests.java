package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Level2StaffRegistrationManagementIntegrationTests {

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
	private JdbcTemplate jdbcTemplate;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	void unauthorizedAndCsrfInvalidRequestsAreRejected() throws Exception {
		Event event = createPublishedEvent(2);
		Registration confirmed = createConfirmed(event, "unauth@example.test");

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), confirmed.getId())))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/waitlist/promote", event.getId())))
				.andExpect(status().isUnauthorized());
	}

	@Test
	@WithMockUser(username = "m17.csrf", roles = "ORGANIZER")
	void rejectsStaffCancellationAndPromotionWithoutValidCsrf() throws Exception {
		Event event = createPublishedEvent(2);
		Registration confirmed = createConfirmed(event, "nocsrf@example.test");

		mockMvc.perform(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), confirmed.getId()))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/staff/events/{eventId}/waitlist/promote", event.getId()))
				.andExpect(status().isForbidden());
	}

	@Test
	@WithMockUser(username = "m17.cancel", roles = "ORGANIZER")
	void staffCanCancelConfirmedAndWaitlistedButNotCheckedInCancelledOrWrongEvent() throws Exception {
		Event event = createPublishedEvent(2);
		Event otherEvent = createPublishedEvent(2);
		StaffUser staff = staffUserRepository.saveAndFlush(new StaffUser(
				"M17 Staff",
				"m17.cancel",
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));

		Registration confirmed = createConfirmed(event, "m17.conf@example.test");
		Registration waitlisted = createWaitlisted(event, "m17.wait@example.test");
		Registration checkedIn = createConfirmed(event, "m17.checked@example.test");
		checkedIn.checkIn(Instant.now().truncatedTo(ChronoUnit.MICROS), staff);
		registrationRepository.saveAndFlush(checkedIn);

		// Cancel CONFIRMED frees capacity and does not auto-promote waitlisted.
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), confirmed.getId())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		mockMvc.perform(get("/api/events/{eventId}", event.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.registeredCount").value(1))
				.andExpect(jsonPath("$.spotsLeft").value(1));

		assertEquals(
				RegistrationStatus.WAITLISTED,
				registrationRepository.findById(waitlisted.getId()).orElseThrow().getStatus());

		// Repeated cancel on CANCELLED is rejected.
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), confirmed.getId())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("ALREADY_CANCELLED"));

		// Cancel CHECKED_IN is rejected.
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), checkedIn.getId())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("CANNOT_CANCEL_CHECKED_IN"));

		// Cancel wrong event registration is rejected.
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						otherEvent.getId(), waitlisted.getId())))
				.andExpect(status().isNotFound());

		// Cancel WAITLISTED succeeds.
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), waitlisted.getId())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
	}

	@Test
	@WithMockUser(username = "m17.promote", roles = "ORGANIZER")
	void manualPromotionRespectsFifoIdTieBreakingCapacityAndEmptyWaitlist() throws Exception {
		staffUserRepository.saveAndFlush(new StaffUser(
				"M17 Promote Staff",
				"m17.promote",
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));
		Event event = createPublishedEvent(1);
		Registration confirmed = createConfirmed(event, "m17.full@example.test");
		Registration waiterOne = createWaitlisted(event, "m17.w1@example.test");
		Registration waiterTwo = createWaitlisted(event, "m17.w2@example.test");

		Timestamp shared = Timestamp.from(Instant.now().truncatedTo(ChronoUnit.MICROS));
		jdbcTemplate.update(
				"UPDATE registrations SET registered_at = ? WHERE id IN (?, ?)",
				shared, waiterOne.getId(), waiterTwo.getId());
		entityManager.clear();

		// Full event rejects promotion.
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/waitlist/promote", event.getId())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("EVENT_FULL"));

		// Cancel confirmed to open 1 slot.
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), confirmed.getId())))
				.andExpect(status().isOk());

		// Promote next waiter promotes waiterOne (lower id on tied timestamp).
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/waitlist/promote", event.getId())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(waiterOne.getId()))
				.andExpect(jsonPath("$.status").value("CONFIRMED"));

		assertEquals(
				RegistrationStatus.WAITLISTED,
				registrationRepository.findById(waiterTwo.getId()).orElseThrow().getStatus());

		// Second promote fails because event is full again (waiterTwo is not promoted).
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/waitlist/promote", event.getId())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("EVENT_FULL"));

		// Cancel waiterOne & waiterTwo, then promote fails with NO_WAITLISTED_ATTENDEES.
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), waiterOne.getId())))
				.andExpect(status().isOk());
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), waiterTwo.getId())))
				.andExpect(status().isOk());

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/waitlist/promote", event.getId())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("NO_WAITLISTED_ATTENDEES"));
	}

	private Event createPublishedEvent(int capacity) {
		return eventRepository.saveAndFlush(new Event(
				"M17 Event " + UUID.randomUUID(),
				"M17 test event",
				"Test Venue",
				Instant.now().plus(2, ChronoUnit.DAYS),
				Instant.now().plus(2, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS),
				capacity,
				EventStatus.PUBLISHED));
	}

	private Registration createConfirmed(Event event, String email) {
		return registrationRepository.saveAndFlush(new Registration(
				event,
				"Confirmed User",
				email,
				"09171234567",
				"M17C-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));
	}

	private Registration createWaitlisted(Event event, String email) {
		return registrationRepository.saveAndFlush(Registration.waitlisted(
				event,
				"Waitlist User",
				email,
				"09171234568",
				"M17W-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));
	}

	private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder) throws Exception {
		MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn();
		var csrfPayload = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
		Cookie xsrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		return builder
				.cookie(xsrfCookie)
				.header(csrfPayload.get("headerName").asString(), csrfPayload.get("token").asString());
	}
}
