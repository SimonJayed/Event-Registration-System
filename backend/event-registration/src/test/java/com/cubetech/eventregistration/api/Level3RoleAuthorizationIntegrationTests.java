package com.cubetech.eventregistration.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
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
class Level3RoleAuthorizationIntegrationTests {

	private static final String TEST_PASSWORD = "role-test-password-2026";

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
	void unauthenticatedRequestsToStaffEndpointsReturnUnauthorized() throws Exception {
		Event event = createEvent(EventStatus.PUBLISHED, 5);
		mockMvc.perform(get("/api/staff/events"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", event.getId()))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins", event.getId()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", "ANY-CODE"))))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void doorStaffAndOrganizerCanAuthenticateCheckSessionAndLogout() throws Exception {
		String doorUsername = "l3.door.auth." + UUID.randomUUID();
		String organizerUsername = "l3.org.auth." + UUID.randomUUID();
		BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
		staffUserRepository.saveAndFlush(new StaffUser("Door User", doorUsername, encoder.encode(TEST_PASSWORD), "DOOR_STAFF"));
		staffUserRepository.saveAndFlush(new StaffUser("Organizer User", organizerUsername, encoder.encode(TEST_PASSWORD), "ORGANIZER"));

		verifyAuthFlow(doorUsername, "DOOR_STAFF");
		verifyAuthFlow(organizerUsername, "ORGANIZER");
	}

	@Test
	void doorStaffCanReadEventsRegistrationsAndCheckInButReceivesForbiddenForOrganizerActions() throws Exception {
		String doorUsername = "l3.door." + UUID.randomUUID();
		staffUserRepository.saveAndFlush(new StaffUser(
				"Door Staff",
				doorUsername,
				new BCryptPasswordEncoder().encode(TEST_PASSWORD),
				"DOOR_STAFF"));

		Event event = createEvent(EventStatus.PUBLISHED, 2);
		Registration confirmed = createRegistration(event, "door.checkin@example.test");

		MockHttpSession session = loginAs(doorUsername);

		mockMvc.perform(get("/api/staff/events").session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == %d)]", event.getId()).exists());

		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", event.getId()).session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.registrations[0].ticketCode").value(confirmed.getTicketCode()));

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins", event.getId()), session)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", confirmed.getTicketCode()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("CHECKED_IN"));

		mockMvc.perform(withCsrf(post("/api/staff/events"), session)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(validEventPayload("Forbidden Create"))))
				.andExpect(status().isForbidden());

		mockMvc.perform(withCsrf(put("/api/staff/events/{eventId}", event.getId()), session)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(validEventPayload("Forbidden Edit"))))
				.andExpect(status().isForbidden());

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/publish", event.getId()), session))
				.andExpect(status().isForbidden());

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/close", event.getId()), session))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/staff/events/{eventId}/registrations/export", event.getId()).session(session))
				.andExpect(status().isForbidden());

		mockMvc.perform(withCsrf(
						post("/api/staff/events/{eventId}/registrations/{regId}/cancel", event.getId(), confirmed.getId()),
						session))
				.andExpect(status().isForbidden());

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/waitlist/promote", event.getId()), session))
				.andExpect(status().isForbidden());

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins/undo", event.getId()), session)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", confirmed.getTicketCode()))))
				.andExpect(status().isForbidden());
	}

	@Test
	@WithMockUser(username = "l3.organizer", roles = "ORGANIZER")
	void organizerRetainsFullAccessToManagementOperations() throws Exception {
		staffUserRepository.saveAndFlush(new StaffUser(
				"L3 Organizer",
				"l3.organizer",
				new BCryptPasswordEncoder().encode(TEST_PASSWORD),
				"ORGANIZER"));
		Event event = createEvent(EventStatus.PUBLISHED, 5);
		Registration confirmed = createRegistration(event, "org.manage@example.test");

		mockMvc.perform(withCsrf(post("/api/staff/events"))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(validEventPayload("Organizer Created"))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("DRAFT"));

		mockMvc.perform(get("/api/staff/events/{eventId}/registrations/export", event.getId()))
				.andExpect(status().isOk());

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						event.getId(), confirmed.getId())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
	}

	private void verifyAuthFlow(String username, String expectedRole) throws Exception {
		MockHttpSession session = loginAs(username);

		mockMvc.perform(get("/api/auth/me").session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value(username))
				.andExpect(jsonPath("$.role").value(expectedRole));

		mockMvc.perform(withCsrf(post("/api/auth/logout"), session))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/auth/me").session(session))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void organizerCanReopenUpcomingClosedEventWhileDoorStaffAndEndedEventsAreBlocked() throws Exception {
		String doorUsername = "l3.door.reopen." + UUID.randomUUID();
		String organizerUsername = "l3.org.reopen." + UUID.randomUUID();
		BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
		staffUserRepository.saveAndFlush(new StaffUser("Door Reopen", doorUsername, encoder.encode(TEST_PASSWORD), "DOOR_STAFF"));
		staffUserRepository.saveAndFlush(new StaffUser("Organizer Reopen", organizerUsername, encoder.encode(TEST_PASSWORD), "ORGANIZER"));

		Instant futureStart = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);
		Event upcomingClosed = eventRepository.saveAndFlush(new Event(
				"Reopenable Event " + UUID.randomUUID(),
				"Future closed event",
				"Test Venue",
				futureStart,
				futureStart.plus(3, ChronoUnit.HOURS),
				10,
				EventStatus.CLOSED));
		createRegistration(upcomingClosed, "preserved." + UUID.randomUUID() + "@example.test");

		Instant pastStart = Instant.now().minus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);
		Event endedClosed = eventRepository.saveAndFlush(new Event(
				"Ended Closed Event " + UUID.randomUUID(),
				"Past closed event",
				"Test Venue",
				pastStart,
				pastStart.plus(2, ChronoUnit.HOURS),
				10,
				EventStatus.CLOSED));

		MockHttpSession doorSession = loginAs(doorUsername);
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/reopen", upcomingClosed.getId()), doorSession))
				.andExpect(status().isForbidden());

		MockHttpSession organizerSession = loginAs(organizerUsername);
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/reopen", upcomingClosed.getId()), organizerSession))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PUBLISHED"))
				.andExpect(jsonPath("$.lifecycle").value("UPCOMING"))
				.andExpect(jsonPath("$.registeredCount").value(1));

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/reopen", endedClosed.getId()), organizerSession))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("EVENT_ALREADY_ENDED"));
	}

	@Test
	void supportsServerSidePaginationAcrossPublicAndStaffEndpoints() throws Exception {
		String organizerUsername = "l3.org.page." + UUID.randomUUID();
		BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
		staffUserRepository.saveAndFlush(new StaffUser("Organizer Page", organizerUsername, encoder.encode(TEST_PASSWORD), "ORGANIZER"));
		Event event = createEvent(EventStatus.PUBLISHED, 10);
		createRegistration(event, "p1." + UUID.randomUUID() + "@example.test");
		createRegistration(event, "p2." + UUID.randomUUID() + "@example.test");
		createRegistration(event, "p3." + UUID.randomUUID() + "@example.test");

		mockMvc.perform(get("/api/events").param("page", "0").param("size", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(2))
				.andExpect(jsonPath("$.items.length()").value(2));

		MockHttpSession organizerSession = loginAs(organizerUsername);
		mockMvc.perform(get("/api/staff/events").session(organizerSession).param("page", "0").param("size", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(2))
				.andExpect(jsonPath("$.items.length()").value(2));

		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", event.getId())
						.session(organizerSession)
						.param("page", "0")
						.param("size", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(2))
				.andExpect(jsonPath("$.totalItems").value(3))
				.andExpect(jsonPath("$.totalPages").value(2))
				.andExpect(jsonPath("$.items.length()").value(2));

		mockMvc.perform(get("/api/staff/audit-logs").session(organizerSession).param("page", "0").param("size", "5"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(5))
				.andExpect(jsonPath("$.items").isArray());
	}

	@Test
	void organizerResetGeneratesSingleUseTempPasswordInvalidatesSessionsAndForcesChange() throws Exception {
		BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
		String orgUsername = "l3.org.reset." + UUID.randomUUID();
		String doorUsername = "l3.door.reset." + UUID.randomUUID();
		staffUserRepository.saveAndFlush(new StaffUser("Org Reset", orgUsername, encoder.encode(TEST_PASSWORD), "ORGANIZER"));
		StaffUser doorUser = staffUserRepository.saveAndFlush(
				new StaffUser("Door Reset", doorUsername, encoder.encode(TEST_PASSWORD), "DOOR_STAFF"));

		MockHttpSession orgSession = loginAs(orgUsername);
		MockHttpSession doorSession = loginAs(doorUsername);

		// Door staff cannot reset passwords.
		mockMvc.perform(withCsrf(post("/api/staff/users/{userId}/reset-password", doorUser.getId()), doorSession))
				.andExpect(status().isForbidden());

		// Organizer initiates reset -> receives single-use temporary password.
		MvcResult resetResult = mockMvc.perform(
						withCsrf(post("/api/staff/users/{userId}/reset-password", doorUser.getId()), orgSession))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.temporaryPassword").isString())
				.andReturn();
		String tempPassword = objectMapper.readTree(resetResult.getResponse().getContentAsString())
				.get("temporaryPassword")
				.asString();

		// Existing door staff session is invalidated.
		mockMvc.perform(get("/api/staff/events").session(doorSession))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error").value("SESSION_EXPIRED"));

		// Door staff signs in with temporary password -> passwordChangeRequired=true and staff APIs blocked.
		MockHttpSession tempSession = loginWithPassword(doorUsername, tempPassword);
		mockMvc.perform(get("/api/auth/me").session(tempSession))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.passwordChangeRequired").value(true));
		mockMvc.perform(get("/api/staff/events").session(tempSession))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error").value("PASSWORD_CHANGE_REQUIRED"));

		// Door staff establishes a new password -> passwordChangeRequired cleared & staff APIs unlocked.
		String finalPassword = "NewSecurePassword!123";
		mockMvc.perform(withCsrf(post("/api/auth/change-password"), tempSession)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"currentPassword", tempPassword,
								"newPassword", finalPassword))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.passwordChangeRequired").value(false));

		mockMvc.perform(get("/api/staff/events").session(tempSession))
				.andExpect(status().isOk());

		// Temporary password is now invalid.
		MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf")).andReturn();
		Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		String token = objectMapper.readTree(csrfResult.getResponse().getContentAsString()).get("token").asString();
		mockMvc.perform(post("/api/auth/login")
						.cookie(csrfCookie)
						.header("X-XSRF-TOKEN", token)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", doorUsername,
								"password", tempPassword))))
				.andExpect(status().isUnauthorized());

		// Audit log recorded the reset.
		mockMvc.perform(get("/api/staff/audit-logs?page=0&size=5&action=STAFF_PASSWORD_RESET").session(orgSession))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].action").value("STAFF_PASSWORD_RESET"))
				.andExpect(jsonPath("$.items[0].targetType").value("STAFF_USER"))
				.andExpect(jsonPath("$.items[0].targetId").value(doorUser.getId()));
	}

	private MockHttpSession loginAs(String username) throws Exception {
		return loginWithPassword(username, TEST_PASSWORD);
	}

	private MockHttpSession loginWithPassword(String username, String password) throws Exception {
		MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn();
		Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		String token = objectMapper.readTree(csrfResult.getResponse().getContentAsString()).get("token").asString();

		MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
						.cookie(csrfCookie)
						.header("X-XSRF-TOKEN", token)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", username,
								"password", password))))
				.andExpect(status().isOk())
				.andReturn();

		return (MockHttpSession) loginResult.getRequest().getSession(false);
	}

	private Event createEvent(EventStatus status, int capacity) {
		Instant start = Instant.now().minus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS);
		return eventRepository.saveAndFlush(new Event(
				"L3 Role Event " + UUID.randomUUID(),
				"Role test description",
				"Test Venue",
				start,
				start.plus(4, ChronoUnit.HOURS),
				capacity,
				status));
	}

	private Registration createRegistration(Event event, String email) {
		return registrationRepository.saveAndFlush(new Registration(
				event,
				"Role Test Attendee",
				email,
				"09171234567",
				"L3-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));
	}

	private Map<String, Object> validEventPayload(String title) {
		return Map.of(
				"title", title,
				"description", "Role test event description",
				"venue", "Cebu Test Venue",
				"startsAt", "2026-12-22T09:00:00+08:00",
				"endsAt", "2026-12-22T17:00:00+08:00",
				"capacity", 20);
	}

	private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder) throws Exception {
		return withCsrf(builder, null);
	}

	private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, MockHttpSession session)
			throws Exception {
		MockHttpServletRequestBuilder csrfRequest = get("/api/auth/csrf");
		if (session != null) {
			csrfRequest = csrfRequest.session(session);
		}
		MvcResult csrfResult = mockMvc.perform(csrfRequest).andExpect(status().isOk()).andReturn();
		Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		String token = objectMapper.readTree(csrfResult.getResponse().getContentAsString()).get("token").asString();
		if (session != null) {
			builder = builder.session(session);
		}
		return builder.cookie(csrfCookie).header("X-XSRF-TOKEN", token);
	}
}
