package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.cubetech.eventregistration.audit.AuditAction;
import com.cubetech.eventregistration.audit.AuditLog;
import com.cubetech.eventregistration.audit.AuditLogRepository;
import com.cubetech.eventregistration.audit.AuditLogService;
import com.cubetech.eventregistration.audit.AuditTargetType;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Level3AuditLogIntegrationTests {

	private static final String TEST_PASSWORD = "audit-test-password-2026";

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
	private AuditLogRepository auditLogRepository;

	@Autowired
	private AuditLogService auditLogService;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Test
	void unauthenticatedAndDoorStaffRequestsToAuditLogsAreRejected() throws Exception {
		mockMvc.perform(get("/api/staff/audit-logs"))
				.andExpect(status().isUnauthorized());

		String doorUsername = "l3.audit.door." + UUID.randomUUID();
		staffUserRepository.saveAndFlush(new StaffUser(
				"Door Staff",
				doorUsername,
				new BCryptPasswordEncoder().encode(TEST_PASSWORD),
				"DOOR_STAFF"));
		MockHttpSession doorSession = loginAs(doorUsername);

		mockMvc.perform(get("/api/staff/audit-logs").session(doorSession))
				.andExpect(status().isForbidden());
	}

	@Test
	void recordsAllEightSuccessfulMutationsExcludesFailuresAndProtectsSensitiveData() throws Exception {
		String organizerUsername = "l3.audit.org." + UUID.randomUUID();
		String doorUsername = "l3.audit.checkin." + UUID.randomUUID();
		BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
		StaffUser organizer = staffUserRepository.saveAndFlush(new StaffUser(
				"Ada Organizer",
				organizerUsername,
				encoder.encode(TEST_PASSWORD),
				"ORGANIZER"));
		StaffUser doorStaff = staffUserRepository.saveAndFlush(new StaffUser(
				"Ben Door",
				doorUsername,
				encoder.encode(TEST_PASSWORD),
				"DOOR_STAFF"));

		MockHttpSession orgSession = loginAs(organizerUsername);
		MockHttpSession doorSession = loginAs(doorUsername);

		long countBefore = auditLogRepository.count();

		// 1. EVENT_CREATED
		MvcResult createRes = mockMvc.perform(withCsrf(post("/api/staff/events"), orgSession)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(eventPayload("Audit Summit 2026", 1))))
				.andExpect(status().isCreated())
				.andReturn();
		Long createdEventId = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asLong();

		// 2. EVENT_UPDATED
		mockMvc.perform(withCsrf(put("/api/staff/events/{eventId}", createdEventId), orgSession)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(eventPayload("Audit Summit 2026 Updated", 1))))
				.andExpect(status().isOk());

		// 3. EVENT_PUBLISHED
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/publish", createdEventId), orgSession))
				.andExpect(status().isOk());

		// 4. EVENT_CLOSED
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/close", createdEventId), orgSession))
				.andExpect(status().isOk());

		// Prepare a same-day published event for registration/check-in mutations
		Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
		Event activeEvent = eventRepository.saveAndFlush(new Event(
				"Audit Active Event",
				"Same day event",
				"Cebu Hall",
				now.minus(1, ChronoUnit.HOURS),
				now.plus(3, ChronoUnit.HOURS),
				1,
				EventStatus.PUBLISHED));
		String confirmedCode = "AUD-CONF-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
		String waitlistedCode = "AUD-WAIT-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
		Registration confirmed = registrationRepository.saveAndFlush(new Registration(
				activeEvent,
				"Sensitive Name One",
				"secret.one@example.test",
				"09171112222",
				confirmedCode));
		Registration waitlisted = registrationRepository.saveAndFlush(Registration.waitlisted(
				activeEvent,
				"Sensitive Name Two",
				"secret.two@example.test",
				"09173334444",
				waitlistedCode));

		// 5. CHECK_IN_COMPLETED (performed by DOOR_STAFF)
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins", activeEvent.getId()), doorSession)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", confirmedCode))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("CHECKED_IN"));

		// Rejected duplicate check-in must NOT create an audit entry
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins", activeEvent.getId()), doorSession)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", confirmedCode))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("ALREADY_CHECKED_IN"));

		// Rejected cancel of CHECKED_IN must NOT create an audit entry
		mockMvc.perform(withCsrf(
						post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
								activeEvent.getId(), confirmed.getId()),
						orgSession))
				.andExpect(status().isConflict());

		// 6. CHECK_IN_UNDONE
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins/undo", activeEvent.getId()), orgSession)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", confirmedCode))))
				.andExpect(status().isOk());

		// Rejected repeated undo must NOT create an audit entry
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins/undo", activeEvent.getId()), orgSession)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", confirmedCode))))
				.andExpect(status().isConflict());

		// 7. REGISTRATION_CANCELLED
		mockMvc.perform(withCsrf(
						post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
								activeEvent.getId(), confirmed.getId()),
						orgSession))
				.andExpect(status().isOk());

		// 8. WAITLIST_PROMOTED
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/waitlist/promote", activeEvent.getId()), orgSession))
				.andExpect(status().isOk());
		assertEquals(
				RegistrationStatus.CONFIRMED,
				registrationRepository.findById(waitlisted.getId()).orElseThrow().getStatus());

		assertEquals(countBefore + 8, auditLogRepository.count());

		// Verify newest-first ordering, actor identity, and limit enforcement
		MvcResult limitedRes = mockMvc.perform(get("/api/staff/audit-logs?limit=3").session(orgSession))
				.andExpect(status().isOk())
				.andReturn();
		JsonNode limitedLogs = objectMapper.readTree(limitedRes.getResponse().getContentAsString());
		assertEquals(3, limitedLogs.size());
		assertEquals("WAITLIST_PROMOTED", limitedLogs.get(0).get("action").asString());
		assertEquals("REGISTRATION_CANCELLED", limitedLogs.get(1).get("action").asString());
		assertEquals("CHECK_IN_UNDONE", limitedLogs.get(2).get("action").asString());

		MvcResult fullRes = mockMvc.perform(get("/api/staff/audit-logs?limit=20").session(orgSession))
				.andExpect(status().isOk())
				.andReturn();
		JsonNode logs = objectMapper.readTree(fullRes.getResponse().getContentAsString());

		// Verify check-in entry recorded doorStaff as actor
		JsonNode checkInEntry = null;
		for (JsonNode node : logs) {
			String details = node.get("details").asString();
			assertFalse(details.contains(confirmedCode));
			assertFalse(details.contains(waitlistedCode));
			assertFalse(details.contains("secret.one@example.test"));
			assertFalse(details.contains("09171112222"));
			assertFalse(details.contains(TEST_PASSWORD));
			if ("CHECK_IN_COMPLETED".equals(node.get("action").asString())
					&& confirmed.getId().equals(node.get("targetId").asLong())) {
				checkInEntry = node;
			}
		}
		assertEquals(doorStaff.getId(), checkInEntry.get("actor").get("id").asLong());
		assertEquals(doorUsername, checkInEntry.get("actor").get("username").asString());
		assertEquals("DOOR_STAFF", checkInEntry.get("actor").get("role").asString());

		assertEquals(organizer.getId(), logs.get(0).get("actor").get("id").asLong());
		assertEquals("ORGANIZER", logs.get(0).get("actor").get("role").asString());
	}

	@Test
	void rollsBackAuditRecordWhenMutationTransactionRollsBack() {
		long beforeCount = auditLogRepository.count();
		String actorUsername = "l3.rollback." + UUID.randomUUID();
		TransactionTemplate requiresNew = new TransactionTemplate(transactionManager);
		requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

		try {
			SecurityContextHolder.getContext().setAuthentication(
					UsernamePasswordAuthenticationToken.authenticated(actorUsername, "n/a", List.of()));
			assertThrows(RuntimeException.class, () -> requiresNew.executeWithoutResult(status -> {
				StaffUser actor = staffUserRepository.saveAndFlush(new StaffUser(
						"Rollback Staff",
						actorUsername,
						new BCryptPasswordEncoder().encode(TEST_PASSWORD),
						"ORGANIZER"));
				auditLogService.record(
						actor,
						AuditAction.EVENT_CREATED,
						AuditTargetType.EVENT,
						999999L,
						"Should roll back");
				throw new RuntimeException("Simulated failure");
			}));
		} finally {
			SecurityContextHolder.clearContext();
		}

		List<AuditLog> recent = auditLogRepository.findRecentWithActor(PageRequest.of(0, 10));
		assertFalse(recent.stream().anyMatch(entry -> entry.getTargetId().equals(999999L)));
		assertEquals(beforeCount, auditLogRepository.count());
	}

	private MockHttpSession loginAs(String username) throws Exception {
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
								"password", TEST_PASSWORD))))
				.andExpect(status().isOk())
				.andReturn();

		return (MockHttpSession) loginResult.getRequest().getSession(false);
	}

	private Map<String, Object> eventPayload(String title, int capacity) {
		return Map.of(
				"title", title,
				"description", "Audit test event description",
				"venue", "Cebu Audit Venue",
				"startsAt", "2026-12-22T09:00:00+08:00",
				"endsAt", "2026-12-22T17:00:00+08:00",
				"capacity", capacity);
	}

	private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, MockHttpSession session)
			throws Exception {
		MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf").session(session))
				.andExpect(status().isOk())
				.andReturn();
		Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		String token = objectMapper.readTree(csrfResult.getResponse().getContentAsString()).get("token").asString();
		return builder.session(session).cookie(csrfCookie).header("X-XSRF-TOKEN", token);
	}
}
