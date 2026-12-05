package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
		"app.rate-limit.enabled=true",
		"app.rate-limit.trust-forwarded-for=false",
		"app.rate-limit.window-seconds=60",
		"app.rate-limit.login-max-requests=3",
		"app.rate-limit.ticket-lookup-max-requests=2",
		"app.rate-limit.ticket-cancel-max-requests=2",
		"app.rate-limit.check-in-max-requests=3"
})
class RateLimitIntegrationTests {

	private static final String TEST_PASSWORD = "rate-limit-password-2026";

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
	void enforcesLimitWithApiErrorResponseAndKeepsEndpointsAndIpsIndependent() throws Exception {
		String ipA = "198.51.100.10";
		String ipB = "198.51.100.11";

		// 3 failed logins from ipA succeed with 401; 4th returns 429
		for (int i = 0; i < 3; i++) {
			mockMvc.perform(withCsrf(post("/api/auth/login"), null)
							.with(req -> {
								req.setRemoteAddr(ipA);
								return req;
							})
							.contentType(MediaType.APPLICATION_JSON)
							.content(objectMapper.writeValueAsString(Map.of(
									"username", "unknown.user",
									"password", "wrong-password"))))
					.andExpect(status().isUnauthorized());
		}

		mockMvc.perform(withCsrf(post("/api/auth/login"), null)
						.header("X-Forwarded-For", ipB)
						.with(req -> {
							req.setRemoteAddr(ipA);
							return req;
						})
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", "unknown.user",
								"password", "wrong-password"))))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().string("Retry-After", "60"))
				.andExpect(jsonPath("$.status").value(429))
				.andExpect(jsonPath("$.error").value("TOO_MANY_REQUESTS"));

		// Different IP (ipB) still has its own login bucket
		mockMvc.perform(withCsrf(post("/api/auth/login"), null)
						.with(req -> {
							req.setRemoteAddr(ipB);
							return req;
						})
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"username", "unknown.user",
								"password", "wrong-password"))))
				.andExpect(status().isUnauthorized());

		// Different endpoint (/api/tickets/lookup) on ipA is still available, then hits its own limit
		for (int i = 0; i < 2; i++) {
			mockMvc.perform(withCsrf(post("/api/tickets/lookup"), null)
							.with(req -> {
								req.setRemoteAddr(ipA);
								return req;
							})
							.contentType(MediaType.APPLICATION_JSON)
							.content(objectMapper.writeValueAsString(Map.of(
									"ticketCode", "MISSING-CODE",
									"email", "missing@example.test"))))
					.andExpect(status().isNotFound());
		}

		mockMvc.perform(withCsrf(post("/api/tickets/lookup"), null)
						.with(req -> {
							req.setRemoteAddr(ipA);
							return req;
						})
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", "MISSING-CODE",
								"email", "missing@example.test"))))
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.error").value("TOO_MANY_REQUESTS"));

		// Unrelated endpoint remains unaffected
		mockMvc.perform(get("/api/events")
						.with(req -> {
							req.setRemoteAddr(ipA);
							return req;
						}))
				.andExpect(status().isOk());
	}

	@Test
	void rejectedCancelAndCheckInRequestsDoNotExecuteUnderlyingMutation() throws Exception {
		String ip = "198.51.100.20";
		String organizerUsername = "rl.org." + UUID.randomUUID();
		staffUserRepository.saveAndFlush(new StaffUser(
				"Rate Limit Organizer",
				organizerUsername,
				new BCryptPasswordEncoder().encode(TEST_PASSWORD),
				"ORGANIZER"));

		Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
		Event event = eventRepository.saveAndFlush(new Event(
				"Rate Limit Event",
				"Rate limit test",
				"Cebu Hall",
				now.minus(1, ChronoUnit.HOURS),
				now.plus(3, ChronoUnit.HOURS),
				5,
				EventStatus.PUBLISHED));
		Registration registration = registrationRepository.saveAndFlush(new Registration(
				event,
				"Protected Attendee",
				"protected@example.test",
				"09171234567",
				"RL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));

		// Exhaust ticket cancel bucket (limit 2) with non-matching lookups
		for (int i = 0; i < 2; i++) {
			mockMvc.perform(withCsrf(post("/api/tickets/cancel"), null)
							.with(req -> {
								req.setRemoteAddr(ip);
								return req;
							})
							.contentType(MediaType.APPLICATION_JSON)
							.content(objectMapper.writeValueAsString(Map.of(
									"ticketCode", "NO-SUCH-TICKET",
									"email", "nobody@example.test"))))
					.andExpect(status().isNotFound());
		}

		// 3rd cancel targeting the real ticket must return 429 and NOT cancel it
		mockMvc.perform(withCsrf(post("/api/tickets/cancel"), null)
						.with(req -> {
							req.setRemoteAddr(ip);
							return req;
						})
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of(
								"ticketCode", registration.getTicketCode(),
								"email", registration.getEmail()))))
				.andExpect(status().isTooManyRequests());

		assertEquals(
				RegistrationStatus.CONFIRMED,
				registrationRepository.findById(registration.getId()).orElseThrow().getStatus());

		// Login from a different IP so login bucket doesn't matter, then exhaust check-in bucket on ip
		MockHttpSession session = loginAs(organizerUsername, "198.51.100.21");
		for (int i = 0; i < 3; i++) {
			mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins", event.getId()), session)
							.with(req -> {
								req.setRemoteAddr(ip);
								return req;
							})
							.contentType(MediaType.APPLICATION_JSON)
							.content(objectMapper.writeValueAsString(Map.of("ticketCode", "WRONG-TICKET"))))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result").value("INVALID_TICKET"));
		}

		// 4th check-in targeting the real ticket must return 429 and NOT check it in
		mockMvc.perform(withCsrf(post("/api/staff/events/{eventId}/check-ins", event.getId()), session)
						.with(req -> {
							req.setRemoteAddr(ip);
							return req;
						})
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("ticketCode", registration.getTicketCode()))))
				.andExpect(status().isTooManyRequests());

		assertEquals(
				RegistrationStatus.CONFIRMED,
				registrationRepository.findById(registration.getId()).orElseThrow().getStatus());
	}

	@Test
	void concurrentRequestsCannotBypassRateLimit() throws Exception {
		String ip = "198.51.100.30";
		int totalRequests = 6;
		CountDownLatch ready = new CountDownLatch(totalRequests);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(totalRequests);

		try {
			List<Future<Integer>> futures = new ArrayList<>();
			for (int i = 0; i < totalRequests; i++) {
				futures.add(executor.submit(() -> {
					ready.countDown();
					assertTrue(start.await(5, TimeUnit.SECONDS));
					MvcResult res = mockMvc.perform(withCsrf(post("/api/tickets/lookup"), null)
									.with(req -> {
										req.setRemoteAddr(ip);
										return req;
									})
									.contentType(MediaType.APPLICATION_JSON)
									.content(objectMapper.writeValueAsString(Map.of(
											"ticketCode", "CONCURRENT-MISSING",
											"email", "concurrent@example.test"))))
							.andReturn();
					return res.getResponse().getStatus();
				}));
			}

			assertTrue(ready.await(5, TimeUnit.SECONDS));
			start.countDown();

			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> future : futures) {
				statuses.add(future.get(10, TimeUnit.SECONDS));
			}

			long passedRateLimit = statuses.stream().filter(s -> s == 404).count();
			long rateLimited = statuses.stream().filter(s -> s == 429).count();
			assertEquals(2, passedRateLimit);
			assertEquals(4, rateLimited);
		} finally {
			executor.shutdownNow();
		}
	}

	private MockHttpSession loginAs(String username, String remoteAddr) throws Exception {
		MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn();
		Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		String token = objectMapper.readTree(csrfResult.getResponse().getContentAsString()).get("token").asString();

		MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
						.with(req -> {
							req.setRemoteAddr(remoteAddr);
							return req;
						})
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

	private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, MockHttpSession session)
			throws Exception {
		MockHttpServletRequestBuilder csrfReq = get("/api/auth/csrf");
		if (session != null) {
			csrfReq = csrfReq.session(session);
		}
		MvcResult csrfResult = mockMvc.perform(csrfReq).andExpect(status().isOk()).andReturn();
		Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
		String token = objectMapper.readTree(csrfResult.getResponse().getContentAsString()).get("token").asString();
		if (session != null) {
			builder = builder.session(session);
		}
		return builder.cookie(csrfCookie).header("X-XSRF-TOKEN", token);
	}
}
