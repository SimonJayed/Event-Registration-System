package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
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
class Level2SchemaAndCapacityIntegrationTests {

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

	@Test
	void flywayV2MigrationAppliedAndClosedEventsRemainVisibleInPublicListing() throws Exception {
		Boolean v2Applied = jdbcTemplate.queryForObject(
				"select success from flyway_schema_history where version = '2'",
				Boolean.class);
		assertEquals(Boolean.TRUE, v2Applied);

		Event closed = eventRepository.saveAndFlush(new Event(
				"Closed Event " + UUID.randomUUID(),
				"Closed event description",
				"Test Venue",
				Instant.now().plus(2, ChronoUnit.DAYS),
				Instant.now().plus(2, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS),
				10,
				EventStatus.CLOSED));

		mockMvc.perform(get("/api/events"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == %d)].status", closed.getId()).value("CLOSED"))
				.andExpect(jsonPath("$[?(@.id == %d)].lifecycle", closed.getId()).value("CLOSED"));

		mockMvc.perform(get("/api/events/{eventId}", closed.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CLOSED"))
				.andExpect(jsonPath("$.lifecycle").value("CLOSED"));
	}

	@Test
	@WithMockUser(username = "m8.staff", roles = "ORGANIZER")
	void onlyConfirmedAndCheckedInRegistrationsConsumeCapacity() throws Exception {
		Event event = createPublishedEvent(2);
		StaffUser staff = staffUserRepository.saveAndFlush(new StaffUser(
				"M8 Staff",
				"m8.staff." + UUID.randomUUID(),
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));

		insertRegistration(event, "confirmed@example.test", RegistrationStatus.CONFIRMED, null, null);
		insertRegistration(
				event,
				"checkedin@example.test",
				RegistrationStatus.CHECKED_IN,
				Instant.now().truncatedTo(ChronoUnit.MICROS),
				staff.getId());
		insertRegistration(event, "waitlisted@example.test", RegistrationStatus.WAITLISTED, null, null);
		insertRegistration(event, "cancelled@example.test", RegistrationStatus.CANCELLED, null, null);

		mockMvc.perform(get("/api/events/{eventId}", event.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.registeredCount").value(2))
				.andExpect(jsonPath("$.spotsLeft").value(0));

		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", event.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totals.registered").value(2))
				.andExpect(jsonPath("$.totals.checkedIn").value(1));
	}

	@Test
	void cancelledEmailCanReRegisterWhileActiveEmailRemainsBlocked() throws Exception {
		Event event = createPublishedEvent(2);
		insertRegistration(event, "rejoin@example.test", RegistrationStatus.CANCELLED, null, null);
		insertRegistration(event, "waitlist.active@example.test", RegistrationStatus.WAITLISTED, null, null);

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Rejoining Attendee",
								"email", "rejoin@example.test",
								"mobile", "09171234567"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("CONFIRMED"));

		mockMvc.perform(postWithCsrf("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Waitlisted Attendee",
								"email", "waitlist.active@example.test",
								"mobile", "09171234568"))))
				.andExpect(status().isConflict());
	}

	@Test
	void databaseRejectsInvalidCheckInStateOnWaitlistedOrCancelledRows() {
		Event event = createPublishedEvent(5);
		StaffUser staff = staffUserRepository.saveAndFlush(new StaffUser(
				"M8 Constraint Staff",
				"m8.constraint." + UUID.randomUUID(),
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));

		DataIntegrityViolationException exception = assertThrows(
				DataIntegrityViolationException.class,
				() -> insertRegistration(
						event,
						"bad.waitlist@example.test",
						RegistrationStatus.WAITLISTED,
						Instant.now().truncatedTo(ChronoUnit.MICROS),
						staff.getId()));
		assertTrue(exception.getMostSpecificCause().getMessage().contains("chk_registrations_check_in_state"));
	}

	private Event createPublishedEvent(int capacity) {
		return eventRepository.saveAndFlush(new Event(
				"M8 Event " + UUID.randomUUID(),
				"M8 test event",
				"Test Venue",
				Instant.now().plus(2, ChronoUnit.DAYS),
				Instant.now().plus(2, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS),
				capacity,
				EventStatus.PUBLISHED));
	}

	private void insertRegistration(
			Event event,
			String email,
			RegistrationStatus status,
			Instant checkedInAt,
			Long checkedInById) {
		jdbcTemplate.update(
				"insert into registrations "
						+ "(event_id, full_name, email, mobile, ticket_code, status, checked_in_at, checked_in_by) "
						+ "values (?, ?, ?, ?, ?, ?, ?, ?)",
				event.getId(),
				"Test Attendee",
				email,
				"09171234567",
				"M8-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(),
				status.name(),
				checkedInAt == null ? null : java.sql.Timestamp.from(checkedInAt),
				checkedInById);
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
