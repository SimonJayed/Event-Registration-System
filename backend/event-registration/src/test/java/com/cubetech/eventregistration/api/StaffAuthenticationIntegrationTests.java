package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.sql.Timestamp;
import java.util.Map;
import java.util.UUID;

import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StaffAuthenticationIntegrationTests {

	private static final String TEST_PASSWORD = "test-only-staff-password";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private StaffUserRepository staffUserRepository;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private RegistrationRepository registrationRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private EntityManager entityManager;

	private String staffUsername;

	@BeforeEach
	void createStaffAccount() {
		staffUsername = "m6.test." + UUID.randomUUID();
		staffUserRepository.save(new StaffUser(
				"Test Staff",
				staffUsername,
				new BCryptPasswordEncoder().encode(TEST_PASSWORD),
				"ORGANIZER"));
	}

	@Test
	void csrfEndpointReturnsTheReadableCookieTokenAndHeaderName() throws Exception {
		MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
				.andExpect(jsonPath("$.token").isNotEmpty())
				.andReturn();

		Cookie csrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
		assertNotNull(csrfCookie);
		assertFalse(csrfCookie.isHttpOnly());
		assertEquals(
				objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asString(),
				csrfCookie.getValue());
	}

	@Test
	void loginPersistsStaffSessionAndLogoutInvalidatesIt() throws Exception {
		CsrfValues csrf = fetchCsrf(null);
		MockHttpSession preAuthenticationSession = new MockHttpSession();
		String previousSessionId = preAuthenticationSession.getId();
		MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
						.session(preAuthenticationSession)
						.with(request -> {
							request.setRequestedSessionIdValid(true);
							return request;
						})
						.cookie(csrf.cookie())
						.header(csrf.headerName(), csrf.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", staffUsername,
								"password", TEST_PASSWORD))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Test Staff"))
				.andExpect(jsonPath("$.username").value(staffUsername))
				.andExpect(jsonPath("$.role").value("ORGANIZER"))
				.andExpect(jsonPath("$.passwordHash").doesNotExist())
				.andExpect(jsonPath("$.password").doesNotExist())
				.andReturn();

		MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertNotNull(session);
		assertNotEquals(previousSessionId, session.getId());
		mockMvc.perform(get("/api/auth/me").session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value(staffUsername))
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		CsrfValues refreshedCsrf = fetchCsrf(session);
		assertNotEquals(csrf.token(), refreshedCsrf.token());
		mockMvc.perform(post("/api/auth/logout")
						.session(session)
						.cookie(refreshedCsrf.cookie())
						.header(refreshedCsrf.headerName(), refreshedCsrf.token()))
				.andExpect(status().isNoContent());

		assertTrue(session.isInvalid());
		mockMvc.perform(get("/api/auth/me").session(session))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void invalidCredentialsReturnTheSameGenericResponse() throws Exception {
		MvcResult unknownUsername = mockMvc.perform(postWithCsrf("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", "missing." + UUID.randomUUID(),
								"password", TEST_PASSWORD))))
				.andReturn();

		MvcResult wrongPassword = mockMvc.perform(postWithCsrf("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", staffUsername,
								"password", "incorrect-test-password"))))
				.andReturn();

		assertEquals(401, unknownUsername.getResponse().getStatus());
		assertEquals(401, wrongPassword.getResponse().getStatus());
		assertEquals(
				unknownUsername.getResponse().getContentAsString(),
				wrongPassword.getResponse().getContentAsString());
		assertTrue(unknownUsername.getResponse().getContentAsString().contains("Invalid username or password"));
	}

	@Test
	void unauthenticatedRequestsToStaffAndCurrentUserEndpointsReturnUnauthorized() throws Exception {
		mockMvc.perform(get("/api/auth/me"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/staff/events"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", 1))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void publicEventAccessDoesNotIncludeNestedRoutes() throws Exception {
		mockMvc.perform(get("/api/events/123/registrations"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void authenticatedNonStaffPrincipalReceivesForbidden() throws Exception {
		mockMvc.perform(get("/api/staff/events")
						.with(user("non-staff").authorities(() -> "ROLE_OTHER")))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", 1)
						.with(user("non-staff").authorities(() -> "ROLE_OTHER")))
				.andExpect(status().isForbidden());
	}

	@Test
	void staffEventListIncludesRegistrationAndCheckInCounts() throws Exception {
		Event event = createPublishedEvent();
		Registration confirmed = createRegistration(event, "Confirmed Attendee", "M6-CONFIRMED-" + UUID.randomUUID());
		Registration checkedIn = createRegistration(event, "Checked In Attendee", "M6-CHECKED-" + UUID.randomUUID());
		markCheckedIn(checkedIn);

		String responseBody = mockMvc.perform(get("/api/staff/events").session(loginStaff()))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();

		var events = objectMapper.readTree(responseBody);
		var matchingEvent = events.valueStream()
				.filter(item -> item.get("id").asLong() == event.getId())
				.findFirst()
				.orElseThrow();
		assertEquals(2, matchingEvent.get("registeredCount").asInt());
		assertEquals(1, matchingEvent.get("checkedInCount").asInt());
		assertNotNull(confirmed.getId());
	}

	@Test
	void staffCanReadAttendeesAndSearchWithoutChangingTotals() throws Exception {
		Event event = createPublishedEvent();
		createRegistration(event, "Alice SearchNeedle", "M6-ALICE-" + UUID.randomUUID());
		Registration checkedIn = createRegistration(event, "Bob Other", "M6-BOB-" + UUID.randomUUID());
		markCheckedIn(checkedIn);
		MockHttpSession session = loginStaff();

		MvcResult fullList = mockMvc.perform(get("/api/staff/events/{eventId}/registrations", event.getId())
						.session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.event.id").value(event.getId()))
				.andExpect(jsonPath("$.event.title").value(event.getTitle()))
				.andExpect(jsonPath("$.event.capacity").value(event.getCapacity()))
				.andExpect(jsonPath("$.totals.registered").value(2))
				.andExpect(jsonPath("$.totals.checkedIn").value(1))
				.andExpect(jsonPath("$.registrations.length()").value(2))
				.andReturn();

		var registrations = objectMapper.readTree(fullList.getResponse().getContentAsString()).get("registrations");
		assertTrue(registrations.get(0).hasNonNull("fullName"));
		assertTrue(registrations.get(0).hasNonNull("email"));
		assertTrue(registrations.get(0).hasNonNull("mobile"));
		assertTrue(registrations.get(0).hasNonNull("ticketCode"));
		assertTrue(registrations.get(0).hasNonNull("registeredAt"));
		assertTrue(registrations.get(0).hasNonNull("status"));
		assertTrue(registrations.get(0).has("checkedInAt"));
		assertTrue(registrations.get(0).get("registeredAt").asString().endsWith("+08:00"));

		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", event.getId())
						.param("search", "searchneedle")
						.session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totals.registered").value(2))
				.andExpect(jsonPath("$.totals.checkedIn").value(1))
				.andExpect(jsonPath("$.registrations.length()").value(1))
				.andExpect(jsonPath("$.registrations[0].fullName").value("Alice SearchNeedle"));

		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", event.getId())
						.param("search", "M6-BOB-")
						.session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.registrations.length()").value(1))
				.andExpect(jsonPath("$.registrations[0].status").value("CHECKED_IN"))
				.andExpect(jsonPath("$.registrations[0].checkedInAt").isNotEmpty());
	}

	@Test
	void staffRegistrationListReturnsNotFoundForUnknownEvent() throws Exception {
		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", Long.MAX_VALUE)
						.session(loginStaff()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("EVENT_NOT_FOUND"));
	}

	@Test
	void unsafeRequestsRequireValidCsrfTokens() throws Exception {
		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", staffUsername,
								"password", TEST_PASSWORD))))
				.andExpect(status().isForbidden());

		Event event = createPublishedEvent();
		mockMvc.perform(post("/api/events/{eventId}/registrations", event.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"fullName", "CSRF Test",
								"email", "csrf.test@example.test",
								"mobile", "09171234567"))))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/tickets/lookup")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", "CSRF-LOOKUP",
								"email", "csrf.test@example.test"))))
				.andExpect(status().isForbidden());

		CsrfValues csrf = fetchCsrf(null);
		mockMvc.perform(post("/api/auth/login")
						.cookie(csrf.cookie())
						.header(csrf.headerName(), "incorrect-token")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", staffUsername,
								"password", TEST_PASSWORD))))
				.andExpect(status().isForbidden());
	}

	@Test
	void logoutRequiresCsrfAndAuthenticatedSession() throws Exception {
		CsrfValues loginCsrf = fetchCsrf(null);
		MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
						.cookie(loginCsrf.cookie())
						.header(loginCsrf.headerName(), loginCsrf.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", staffUsername,
								"password", TEST_PASSWORD))))
				.andExpect(status().isOk())
				.andReturn();
		MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertNotNull(session);

		mockMvc.perform(post("/api/auth/logout").session(session))
				.andExpect(status().isForbidden());

		CsrfValues logoutCsrf = fetchCsrf(session);
		mockMvc.perform(post("/api/auth/logout")
						.session(session)
						.cookie(logoutCsrf.cookie())
						.header(logoutCsrf.headerName(), logoutCsrf.token()))
				.andExpect(status().isNoContent());
	}

	private MockHttpServletRequestBuilder postWithCsrf(String url, Object... uriVariables) throws Exception {
		CsrfValues csrf = fetchCsrf(null);
		return post(url, uriVariables)
				.cookie(csrf.cookie())
				.header(csrf.headerName(), csrf.token());
	}

	private CsrfValues fetchCsrf(MockHttpSession session) throws Exception {
		MockHttpServletRequestBuilder request = get("/api/auth/csrf");
		if (session != null) {
			request.session(session);
		}

		MvcResult result = mockMvc.perform(request)
				.andExpect(status().isOk())
				.andReturn();
		Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
		String responseBody = result.getResponse().getContentAsString();
		String headerName = objectMapper.readTree(responseBody).get("headerName").asString();
		String token = objectMapper.readTree(responseBody).get("token").asString();
		assertNotNull(cookie);
		return new CsrfValues(cookie, headerName, token);
	}

	private MockHttpSession loginStaff() throws Exception {
		CsrfValues csrf = fetchCsrf(null);
		MvcResult result = mockMvc.perform(post("/api/auth/login")
						.cookie(csrf.cookie())
						.header(csrf.headerName(), csrf.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", staffUsername,
								"password", TEST_PASSWORD))))
				.andExpect(status().isOk())
				.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}

	private Event createPublishedEvent() {
		Instant startsAt = Instant.parse("2030-01-01T10:00:00Z");
		return eventRepository.save(new Event(
				"CSRF test event " + UUID.randomUUID(),
				"CSRF integration test",
				"Test venue",
				startsAt,
				startsAt.plusSeconds(3600),
				10,
				EventStatus.PUBLISHED));
	}

	private Registration createRegistration(Event event, String fullName, String ticketCode) {
		return registrationRepository.saveAndFlush(new Registration(
				event,
				fullName,
				UUID.randomUUID() + "@example.test",
				"09171234567",
				ticketCode));
	}

	private void markCheckedIn(Registration registration) {
		jdbcTemplate.update(
				"UPDATE registrations SET status = ?, checked_in_at = ?, checked_in_by = ? WHERE id = ?",
				"CHECKED_IN",
				Timestamp.from(Instant.parse("2026-01-15T10:00:00Z")),
				staffUserRepository.findByUsername(staffUsername).orElseThrow().getId(),
				registration.getId());
		entityManager.clear();
	}

	private record CsrfValues(Cookie cookie, String headerName, String token) {
	}
}
