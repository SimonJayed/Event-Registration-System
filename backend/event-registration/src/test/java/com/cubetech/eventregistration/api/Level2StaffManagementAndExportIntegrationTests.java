package com.cubetech.eventregistration.api;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.http.MediaType;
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
class Level2StaffManagementAndExportIntegrationTests {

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

	@Test
	void unauthenticatedUsersCannotCreateEventsOrExportCsv() throws Exception {
		mockMvc.perform(withCsrf(post("/api/staff/events"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(validEventPayload("Unauthorized Event", 20))))
				.andExpect(status().isUnauthorized());

		Event event = createEvent(EventStatus.PUBLISHED, 10);
		mockMvc.perform(get("/api/staff/events/{eventId}/registrations/export", event.getId()))
				.andExpect(status().isUnauthorized());
	}

	@Test
	@WithMockUser(username = "m11.staff", roles = "ORGANIZER")
	void staffCanCreateDraftEditPublishAndCloseEventWithoutDeletingRegistrations() throws Exception {
		staffUserRepository.saveAndFlush(new StaffUser(
				"M11 Staff",
				"m11.staff",
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));
		MvcResult createResult = mockMvc.perform(withCsrf(post("/api/staff/events"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(validEventPayload("Draft Summit 2026", 25))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("DRAFT"))
				.andExpect(jsonPath("$.title").value("Draft Summit 2026"))
				.andExpect(jsonPath("$.startsAt").value(containsString("+08:00")))
				.andReturn();

		Long eventId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

		mockMvc.perform(get("/api/events/{eventId}", eventId))
				.andExpect(status().isNotFound());

		// Reject invalid event details (end before start)
		mockMvc.perform(withCsrf(put("/api/staff/events/{eventId}", eventId))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"title", "Invalid Time",
								"description", "Desc",
								"venue", "Venue",
								"startsAt", "2026-12-20T17:00:00+08:00",
								"endsAt", "2026-12-20T09:00:00+08:00",
								"capacity", 10))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.validTimeRange").exists());

		// Edit draft event
		mockMvc.perform(withCsrf(put("/api/staff/events/{eventId}", eventId))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(validEventPayload("Published Summit 2026", 30))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.title").value("Published Summit 2026"))
				.andExpect(jsonPath("$.capacity").value(30));

		// Publish draft event
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/publish", eventId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PUBLISHED"));

		// Publishing again is rejected
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/publish", eventId)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("INVALID_EVENT_STATUS"));

		// Register an attendee while published
		MvcResult regResult = mockMvc.perform(withCsrf(post("/api/events/{eventId}/registrations", eventId))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Preserved Attendee",
								"email", "preserved@example.test",
								"mobile", "09171234567"))))
				.andExpect(status().isCreated())
				.andReturn();
		String ticketCode = objectMapper.readTree(regResult.getResponse().getContentAsString())
				.get("ticketCode").asString();

		// Close published event
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/close", eventId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CLOSED"));

		// Closed event rejects new registrations and waitlist entries
		mockMvc.perform(withCsrf(post("/api/events/{eventId}/registrations", eventId))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Blocked Attendee",
								"email", "blocked@example.test",
								"mobile", "09171234568"))))
				.andExpect(status().isNotFound());

		mockMvc.perform(withCsrf(post("/api/events/{eventId}/waitlist", eventId))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "Blocked Waiter",
								"email", "blocked.wait@example.test",
								"mobile", "09171234569"))))
				.andExpect(status().isNotFound());

		// Existing registration and ticket lookup remain preserved
		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", eventId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totals.registered").value(1))
				.andExpect(jsonPath("$.registrations[0].ticketCode").value(ticketCode));

		mockMvc.perform(withCsrf(post("/api/tickets/lookup"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", ticketCode,
								"email", "preserved@example.test"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CONFIRMED"));
	}

	@Test
	@WithMockUser(username = "m11.cap", roles = "ORGANIZER")
	void rejectsCapacityReductionBelowConfirmedAndCheckedInRegistrations() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 5);
		StaffUser staff = staffUserRepository.saveAndFlush(new StaffUser(
				"M11 Cap Staff",
				"m11.cap",
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));
		registrationRepository.saveAndFlush(new Registration(
				event, "One", "one@example.test", "09171234567", "CAP-1-" + UUID.randomUUID()));
		Registration two = registrationRepository.saveAndFlush(new Registration(
				event, "Two", "two@example.test", "09171234568", "CAP-2-" + UUID.randomUUID()));
		two.checkIn(Instant.now().truncatedTo(ChronoUnit.MICROS), staff);
		registrationRepository.saveAndFlush(two);

		mockMvc.perform(withCsrf(put("/api/staff/events/{eventId}", event.getId()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(validEventPayload("Too Small", 1))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("CAPACITY_BELOW_REGISTERED"));
	}

	@Test
	@WithMockUser(username = "m12.staff", roles = "ORGANIZER")
	void undoesValidCheckInAndRejectsUndoForNonCheckedInRegistration() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 5);
		StaffUser staff = staffUserRepository.saveAndFlush(new StaffUser(
				"M12 Staff",
				"m12.staff",
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));
		Registration registration = registrationRepository.saveAndFlush(new Registration(
				event,
				"Undo Target",
				"undo@example.test",
				"09171234567",
				"UNDO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));
		registration.checkIn(Instant.now().truncatedTo(ChronoUnit.MICROS), staff);
		registrationRepository.saveAndFlush(registration);

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins/undo", event.getId()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", registration.getTicketCode()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.checkedInAt").doesNotExist());

		Registration reverted = registrationRepository.findById(registration.getId()).orElseThrow();
		assertEquals(RegistrationStatus.CONFIRMED, reverted.getStatus());
		assertNull(reverted.getCheckedInAt());
		assertNull(reverted.getCheckedInBy());

		// Repeated undo on CONFIRMED registration is rejected
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins/undo", event.getId()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", registration.getTicketCode()))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("NOT_CHECKED_IN"));
	}

	@Test
	@WithMockUser(username = "m12.csv", roles = "ORGANIZER")
	void exportsCsvWithEscapingAndFormulaInjectionProtection() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 10);
		registrationRepository.saveAndFlush(new Registration(
				event,
				"=cmd('calc'), \"Special\" User",
				"csv.special@example.test",
				"09171234567",
				"CSV-1-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase()));
		registrationRepository.saveAndFlush(new Registration(
				event,
				"Normal Attendee",
				"csv.normal@example.test",
				"09171234568",
				"CSV-2-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase()));

		MvcResult csvResult = mockMvc.perform(get("/api/staff/events/{eventId}/registrations/export", event.getId()))
				.andExpect(status().isOk())
				.andExpect(content().contentType("text/csv;charset=UTF-8"))
				.andExpect(header().string(
						"Content-Disposition",
						"attachment; filename=\"event-" + event.getId() + "-attendees.csv\""))
				.andReturn();

		String csv = csvResult.getResponse().getContentAsString();
		assertTrue(csv.startsWith("Ticket Code,Full Name,Email,Mobile,Registered At,Status,Check-in Time\n"));
		assertTrue(csv.contains("\"'=cmd('calc'), \"\"Special\"\" User\""));
		assertTrue(csv.contains("Normal Attendee"));
		assertTrue(csv.contains("\"=\"\"09171234567\"\"\""));
		assertTrue(csv.matches("(?s).*\\d{2} [A-Z][a-z]{2} \\d{4}, \\d{2}:\\d{2} (AM|PM).*"));

		// Search filter applies to export as well
		MvcResult filteredResult = mockMvc.perform(
						get("/api/staff/events/{eventId}/registrations/export", event.getId())
								.param("search", "Normal"))
				.andExpect(status().isOk())
				.andReturn();
		String filteredCsv = filteredResult.getResponse().getContentAsString();
		assertTrue(filteredCsv.contains("Normal Attendee"));
		assertFalse(filteredCsv.contains("csv.special@example.test"));
	}

	private Event createEvent(EventStatus status, int capacity) {
		return eventRepository.saveAndFlush(new Event(
				"M11/M12 Event " + UUID.randomUUID(),
				"Test description",
				"Test Venue",
				Instant.now().plus(2, ChronoUnit.DAYS),
				Instant.now().plus(2, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS),
				capacity,
				status));
	}

	private static Map<String, Object> validEventPayload(String title, int capacity) {
		return Map.of(
				"title", title,
				"description", "Community event description",
				"venue", "Cebu IT Park",
				"startsAt", "2026-12-20T09:00:00+08:00",
				"endsAt", "2026-12-20T17:00:00+08:00",
				"capacity", capacity);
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
