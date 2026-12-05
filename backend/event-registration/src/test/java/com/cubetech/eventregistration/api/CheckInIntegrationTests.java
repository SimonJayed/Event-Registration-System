package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.cubetech.eventregistration.checkin.CheckInResponse;
import com.cubetech.eventregistration.checkin.CheckInResult;
import com.cubetech.eventregistration.checkin.CheckInService;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class CheckInIntegrationTests {

	private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
	private static final String TEST_PASSWORD = "check-in-test-password";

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

	@Autowired
	private CheckInService checkInService;

	private final List<Long> eventIds = new ArrayList<>();
	private final List<Long> registrationIds = new ArrayList<>();
	private Long staffUserId;
	private String staffUsername;

	@BeforeEach
	void createStaffAccount() {
		staffUsername = "m7.checkin." + UUID.randomUUID();
		StaffUser staffUser = staffUserRepository.saveAndFlush(new StaffUser(
				"Check-in Test Staff",
				staffUsername,
				new BCryptPasswordEncoder().encode(TEST_PASSWORD),
				"ORGANIZER"));
		staffUserId = staffUser.getId();
	}

	@AfterEach
	void removeTestData() {
		registrationIds.forEach(registrationRepository::deleteById);
		eventIds.forEach(eventRepository::deleteById);
		if (staffUserId != null) {
			jdbcTemplate.update("DELETE FROM audit_logs WHERE staff_user_id = ?", staffUserId);
			staffUserRepository.deleteById(staffUserId);
		}
		eventIds.clear();
		registrationIds.clear();
	}

	@Test
	void checksInConfirmedRegistrationAndRecordsTimestampAndStaff() throws Exception {
		Event event = createEvent(LocalDate.now(MANILA));
		Registration registration = createRegistration(event, "CHECKIN-" + UUID.randomUUID());
		MockHttpSession session = loginStaff();

		MvcResult result = postCheckIn(session, event.getId(), registration.getTicketCode())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("CHECKED_IN"))
				.andExpect(jsonPath("$.attendeeName").value(registration.getFullName()))
				.andReturn();

		OffsetDateTime responseTime = OffsetDateTime.parse(
				objectMapper.readTree(result.getResponse().getContentAsString())
						.get("checkedInAt").asString());
		Registration checkedIn = registrationRepository.findById(registration.getId()).orElseThrow();
		assertEquals(RegistrationStatus.CHECKED_IN, checkedIn.getStatus());
		assertEquals(responseTime.toInstant(), checkedIn.getCheckedInAt());
		assertEquals(MANILA.getRules().getOffset(responseTime.toInstant()), responseTime.getOffset());
		assertEquals(staffUserId, checkedInById(registration.getId()));
	}

	@Test
	void repeatedCheckInReturnsOriginalTimestamp() throws Exception {
		Event event = createEvent(LocalDate.now(MANILA));
		Registration registration = createRegistration(event, "ALREADY-" + UUID.randomUUID());
		Instant originalTimestamp = Instant.now().truncatedTo(ChronoUnit.MICROS).minusSeconds(30);
		markCheckedIn(registration, originalTimestamp);
		MockHttpSession session = loginStaff();

		MvcResult result = postCheckIn(session, event.getId(), registration.getTicketCode())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("ALREADY_CHECKED_IN"))
				.andExpect(jsonPath("$.attendeeName").value(registration.getFullName()))
				.andReturn();

		OffsetDateTime responseTime = OffsetDateTime.parse(
				objectMapper.readTree(result.getResponse().getContentAsString())
						.get("checkedInAt").asString());
		assertEquals(OffsetDateTime.ofInstant(originalTimestamp, MANILA), responseTime);

		Registration unchanged = registrationRepository.findById(registration.getId()).orElseThrow();
		assertEquals(originalTimestamp, unchanged.getCheckedInAt());
		assertEquals(RegistrationStatus.CHECKED_IN, unchanged.getStatus());
		assertEquals(staffUserId, checkedInById(registration.getId()));
	}

	@Test
	void unknownAndWrongEventTicketsReturnGenericInvalidTicket() throws Exception {
		Event event = createEvent(LocalDate.now(MANILA));
		Event otherEvent = createEvent(LocalDate.now(MANILA));
		Registration registration = createRegistration(otherEvent, "WRONG-EVENT-" + UUID.randomUUID());
		MockHttpSession session = loginStaff();

		postCheckIn(session, event.getId(), "UNKNOWN-" + UUID.randomUUID())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("INVALID_TICKET"))
				.andExpect(jsonPath("$.message").value("Invalid ticket"))
				.andExpect(jsonPath("$.attendeeName").doesNotExist());
		postCheckIn(session, event.getId(), registration.getTicketCode())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("INVALID_TICKET"))
				.andExpect(jsonPath("$.message").value("Invalid ticket"))
				.andExpect(jsonPath("$.attendeeName").doesNotExist());
	}

	@Test
	void waitlistedAndCancelledTicketsReturnStatusSpecificRejectionWithoutExposingAttendee() throws Exception {
		Event event = createEvent(LocalDate.now(MANILA));
		Registration waitlisted = registrationRepository.saveAndFlush(Registration.waitlisted(
				event,
				"Waitlist Person",
				"waitlist." + UUID.randomUUID() + "@example.test",
				"09171234567",
				"WAIT-" + UUID.randomUUID()));
		registrationIds.add(waitlisted.getId());

		Registration cancelled = createRegistration(event, "CANC-" + UUID.randomUUID());
		cancelled.cancel();
		registrationRepository.saveAndFlush(cancelled);

		MockHttpSession session = loginStaff();
		postCheckIn(session, event.getId(), waitlisted.getTicketCode())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("WAITLISTED"))
				.andExpect(jsonPath("$.message").value("On waitlist \u2014 not confirmed"))
				.andExpect(jsonPath("$.attendeeName").doesNotExist());

		postCheckIn(session, event.getId(), cancelled.getTicketCode())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("CANCELLED"))
				.andExpect(jsonPath("$.message").value("Cancelled"))
				.andExpect(jsonPath("$.attendeeName").doesNotExist());

		assertEquals(RegistrationStatus.WAITLISTED, registrationRepository.findById(waitlisted.getId()).orElseThrow().getStatus());
		assertEquals(RegistrationStatus.CANCELLED, registrationRepository.findById(cancelled.getId()).orElseThrow().getStatus());
	}

	@Test
	void rejectsCheckInForEventOutsideItsManilaCalendarDate() throws Exception {
		Event event = createEvent(LocalDate.now(MANILA).minusDays(1));
		Registration registration = createRegistration(event, "PAST-" + UUID.randomUUID());

		postCheckIn(loginStaff(), event.getId(), registration.getTicketCode())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("INVALID_TICKET"))
				.andExpect(jsonPath("$.attendeeName").doesNotExist());

		Registration unchanged = registrationRepository.findById(registration.getId()).orElseThrow();
		assertEquals(RegistrationStatus.CONFIRMED, unchanged.getStatus());
		assertNull(unchanged.getCheckedInAt());
		assertNull(unchanged.getCheckedInBy());
	}

	@Test
	void concurrentAttemptsCheckInOnlyOnce() throws Exception {
		Event event = createEvent(LocalDate.now(MANILA));
		Registration registration = createRegistration(event, "CONCURRENT-" + UUID.randomUUID());
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);

		try {
			Future<CheckInResponse> first = executor.submit(
					() -> attemptCheckIn(event.getId(), registration.getTicketCode(), ready, start));
			Future<CheckInResponse> second = executor.submit(
					() -> attemptCheckIn(event.getId(), registration.getTicketCode(), ready, start));
			assertTrue(ready.await(5, TimeUnit.SECONDS));
			start.countDown();

			CheckInResponse firstResponse = first.get(10, TimeUnit.SECONDS);
			CheckInResponse secondResponse = second.get(10, TimeUnit.SECONDS);
			assertEquals(1, List.of(firstResponse, secondResponse).stream()
					.filter(response -> response.result() == CheckInResult.CHECKED_IN)
					.count());
			assertEquals(1, List.of(firstResponse, secondResponse).stream()
					.filter(response -> response.result() == CheckInResult.ALREADY_CHECKED_IN)
					.count());
			assertEquals(firstResponse.checkedInAt(), secondResponse.checkedInAt());
		} finally {
			executor.shutdownNow();
		}

		Registration checkedIn = registrationRepository.findById(registration.getId()).orElseThrow();
		assertEquals(RegistrationStatus.CHECKED_IN, checkedIn.getStatus());
		assertNotNull(checkedIn.getCheckedInAt());
		assertEquals(staffUserId, checkedInById(registration.getId()));
	}

	@Test
	void staffAttendeeListAndTotalsReflectSuccessfulCheckIn() throws Exception {
		Event event = createEvent(LocalDate.now(MANILA));
		Registration registration = createRegistration(event, "TOTALS-" + UUID.randomUUID());
		MockHttpSession session = loginStaff();
		postCheckIn(session, event.getId(), registration.getTicketCode())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("CHECKED_IN"));

		var eventList = mockMvc.perform(get("/api/staff/events").session(session))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		var events = objectMapper.readTree(eventList);
		var staffEvent = events.valueStream()
				.filter(item -> item.get("id").asLong() == event.getId())
				.findFirst()
				.orElseThrow();
		assertEquals(1, staffEvent.get("registeredCount").asInt());
		assertEquals(1, staffEvent.get("checkedInCount").asInt());
		mockMvc.perform(get("/api/staff/events/{eventId}/registrations", event.getId()).session(session))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totals.registered").value(1))
				.andExpect(jsonPath("$.totals.checkedIn").value(1))
				.andExpect(jsonPath("$.registrations[0].status").value("CHECKED_IN"))
				.andExpect(jsonPath("$.registrations[0].checkedInAt").isNotEmpty());
	}

	@Test
	void checkInRequiresStaffAuthenticationAndValidCsrf() throws Exception {
		Event event = createEvent(LocalDate.now(MANILA));
		Registration registration = createRegistration(event, "SECURITY-" + UUID.randomUUID());
		CsrfValues csrf = fetchCsrf(null);
		String requestBody = objectMapper.writeValueAsString(Map.of("ticketCode", registration.getTicketCode()));

		mockMvc.perform(post("/api/staff/events/{eventId}/check-ins", event.getId())
						.cookie(csrf.cookie())
						.header(csrf.headerName(), csrf.token())
						.contentType(MediaType.APPLICATION_JSON)
						.content(requestBody))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/staff/events/{eventId}/check-ins", event.getId())
						.session(loginStaff())
						.contentType(MediaType.APPLICATION_JSON)
						.content(requestBody))
				.andExpect(status().isForbidden());
	}

	private Event createEvent(LocalDate eventDate) {
		Instant startsAt = eventDate.atTime(9, 0).atZone(MANILA).toInstant();
		Event event = eventRepository.saveAndFlush(new Event(
				"M7 check-in event " + UUID.randomUUID(),
				"M7 check-in integration test",
				"Test venue",
				startsAt,
				startsAt.plusSeconds(3600),
				10,
				EventStatus.PUBLISHED));
		eventIds.add(event.getId());
		return event;
	}

	private Registration createRegistration(Event event, String ticketCode) {
		Registration registration = registrationRepository.saveAndFlush(new Registration(
				event,
				"Check-in Attendee",
				UUID.randomUUID() + "@example.test",
				"09171234567",
				ticketCode));
		registrationIds.add(registration.getId());
		return registration;
	}

	private void markCheckedIn(Registration registration, Instant timestamp) {
		jdbcTemplate.update(
				"UPDATE registrations SET status = ?, checked_in_at = ?, checked_in_by = ? WHERE id = ?",
				"CHECKED_IN",
				java.sql.Timestamp.from(timestamp),
				staffUserId,
				registration.getId());
	}

	private Long checkedInById(Long registrationId) {
		return jdbcTemplate.queryForObject(
				"SELECT checked_in_by FROM registrations WHERE id = ?",
				Long.class,
				registrationId);
	}

	private ResultActions postCheckIn(MockHttpSession session, Long eventId, String ticketCode)
			throws Exception {
		CsrfValues csrf = fetchCsrf(session);
		return mockMvc.perform(post("/api/staff/events/{eventId}/check-ins", eventId)
				.session(session)
				.cookie(csrf.cookie())
				.header(csrf.headerName(), csrf.token())
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(Map.of("ticketCode", ticketCode))));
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
		var csrfResponse = objectMapper.readTree(result.getResponse().getContentAsString());
		assertNotNull(cookie);
		return new CsrfValues(
				cookie,
				csrfResponse.get("headerName").asString(),
				csrfResponse.get("token").asString());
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

	private CheckInResponse attemptCheckIn(
			Long eventId,
			String ticketCode,
			CountDownLatch ready,
			CountDownLatch start) throws Exception {
		ready.countDown();
		if (!start.await(5, TimeUnit.SECONDS)) {
			throw new IllegalStateException("Concurrent check-in test did not start.");
		}
		return checkInService.checkIn(eventId, ticketCode, staffUsername);
	}

	private record CsrfValues(Cookie cookie, String headerName, String token) {
	}
}
