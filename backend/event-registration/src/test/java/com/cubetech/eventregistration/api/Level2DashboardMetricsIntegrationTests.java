package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.cubetech.eventregistration.common.time.ApiTime;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Level2DashboardMetricsIntegrationTests {

	private static final ZoneId MANILA = ZoneId.of("Asia/Manila");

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
	void unauthenticatedRequestToStaffEventsIsRejected() throws Exception {
		mockMvc.perform(get("/api/staff/events"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	@WithMockUser(username = "m18.metrics", roles = "ORGANIZER")
	void computesAllSixMetricsSeparatelyAndUpdatesAcrossLifecycleTransitions() throws Exception {
		StaffUser staff = staffUserRepository.saveAndFlush(new StaffUser(
				"M18 Staff",
				"m18.metrics",
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));

		// Future event -> noShowCount must be null before start.
		Event futureEvent = eventRepository.saveAndFlush(new Event(
				"M18 Future " + UUID.randomUUID(),
				"Future event",
				"Venue",
				Instant.now().plus(2, ChronoUnit.DAYS),
				Instant.now().plus(2, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS),
				10,
				EventStatus.PUBLISHED));
		createConfirmed(futureEvent, "f.conf@example.test");
		Registration futureCheckedIn = createConfirmed(futureEvent, "f.checked@example.test");
		futureCheckedIn.checkIn(Instant.now().truncatedTo(ChronoUnit.MICROS), staff);
		registrationRepository.saveAndFlush(futureCheckedIn);
		Registration futureWaitlisted = createWaitlisted(futureEvent, "f.wait@example.test");
		Registration futureCancelled = createConfirmed(futureEvent, "f.canc@example.test");
		futureCancelled.cancel();
		registrationRepository.saveAndFlush(futureCancelled);

		JsonNode futureNode = findEventNode(futureEvent.getId());
		assertEquals(10, futureNode.get("capacity").asInt());
		assertEquals(2, futureNode.get("registeredCount").asInt());
		assertEquals(1, futureNode.get("confirmedCount").asInt());
		assertEquals(1, futureNode.get("checkedInCount").asInt());
		assertEquals(1, futureNode.get("waitlistedCount").asInt());
		assertEquals(1, futureNode.get("cancelledCount").asInt());
		assertTrue(futureNode.get("noShowCount").isNull());

		// Cancel confirmed & promote waiter -> confirmedCount=1, waitlistedCount=0, cancelledCount=2.
		Registration toCancel = registrationRepository.findAllByEvent_IdOrderByRegisteredAtDesc(futureEvent.getId())
				.stream()
				.filter(r -> r.getEmail().equals("f.conf@example.test"))
				.findFirst()
				.orElseThrow();
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/registrations/{regId}/cancel",
						futureEvent.getId(), toCancel.getId())))
				.andExpect(status().isOk());
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/waitlist/promote", futureEvent.getId())))
				.andExpect(status().isOk());

		JsonNode afterPromote = findEventNode(futureEvent.getId());
		assertEquals(2, afterPromote.get("registeredCount").asInt());
		assertEquals(1, afterPromote.get("confirmedCount").asInt());
		assertEquals(0, afterPromote.get("waitlistedCount").asInt());
		assertEquals(2, afterPromote.get("cancelledCount").asInt());
		assertEquals(
				com.cubetech.eventregistration.registration.RegistrationStatus.CONFIRMED,
				registrationRepository.findById(futureWaitlisted.getId()).orElseThrow().getStatus());

		// Started today in Manila -> noShowCount equals CONFIRMED only, and updates on check-in/undo.
		Event startedToday = eventRepository.saveAndFlush(new Event(
				"M18 Started " + UUID.randomUUID(),
				"Started event",
				"Venue",
				Instant.now().minus(1, ChronoUnit.HOURS),
				Instant.now().plus(3, ChronoUnit.HOURS),
				5,
				EventStatus.PUBLISHED));
		Registration sConf1 = createConfirmed(startedToday, "s.conf1@example.test");
		createConfirmed(startedToday, "s.conf2@example.test");
		createWaitlisted(startedToday, "s.wait@example.test");

		JsonNode startedBeforeCheckIn = findEventNode(startedToday.getId());
		assertEquals(2, startedBeforeCheckIn.get("confirmedCount").asInt());
		assertEquals(0, startedBeforeCheckIn.get("checkedInCount").asInt());
		assertEquals(2, startedBeforeCheckIn.get("noShowCount").asInt());

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins", startedToday.getId()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"ticketCode\":\"" + sConf1.getTicketCode() + "\"}"))
				.andExpect(status().isOk());

		JsonNode startedAfterCheckIn = findEventNode(startedToday.getId());
		assertEquals(1, startedAfterCheckIn.get("confirmedCount").asInt());
		assertEquals(1, startedAfterCheckIn.get("checkedInCount").asInt());
		assertEquals(1, startedAfterCheckIn.get("noShowCount").asInt());

		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins/undo", startedToday.getId()))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"ticketCode\":\"" + sConf1.getTicketCode() + "\"}"))
				.andExpect(status().isOk());

		JsonNode startedAfterUndo = findEventNode(startedToday.getId());
		assertEquals(2, startedAfterUndo.get("confirmedCount").asInt());
		assertEquals(0, startedAfterUndo.get("checkedInCount").asInt());
		assertEquals(2, startedAfterUndo.get("noShowCount").asInt());
	}

	@Test
	void manilaStartTimeBoundaryControlsNoShowEligibility() {
		Instant manilaStart = LocalDateTime.of(2026, 12, 10, 9, 0).atZone(MANILA).toInstant();
		assertFalse(ApiTime.hasStartedInManila(manilaStart, manilaStart.minusSeconds(1)));
		assertTrue(ApiTime.hasStartedInManila(manilaStart, manilaStart));
		assertTrue(ApiTime.hasStartedInManila(manilaStart, manilaStart.plusSeconds(1)));
	}

	private JsonNode findEventNode(Long eventId) throws Exception {
		MvcResult result = mockMvc.perform(get("/api/staff/events"))
				.andExpect(status().isOk())
				.andReturn();
		JsonNode array = objectMapper.readTree(result.getResponse().getContentAsString());
		for (JsonNode item : array) {
			if (item.get("id").asLong() == eventId) {
				return item;
			}
		}
		throw new AssertionError("Event not found in /api/staff/events response: " + eventId);
	}

	private Registration createConfirmed(Event event, String email) {
		return registrationRepository.saveAndFlush(new Registration(
				event,
				"Confirmed User",
				email,
				"09171234567",
				"M18C-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));
	}

	private Registration createWaitlisted(Event event, String email) {
		return registrationRepository.saveAndFlush(Registration.waitlisted(
				event,
				"Waitlist User",
				email,
				"09171234568",
				"M18W-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));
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
