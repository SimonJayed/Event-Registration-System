package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.cubetech.eventregistration.audit.AuditAction;
import com.cubetech.eventregistration.audit.AuditLog;
import com.cubetech.eventregistration.audit.AuditLogRepository;
import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.staff.StaffEventService;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import com.cubetech.eventregistration.staff.dto.StaffRegistrationResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@SpringBootTest
class ConcurrentWaitlistPromotionIntegrationTests {

	@Autowired
	private StaffEventService staffEventService;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private RegistrationRepository registrationRepository;

	@Autowired
	private StaffUserRepository staffUserRepository;

	@Autowired
	private AuditLogRepository auditLogRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private Long createdEventId;
	private Long createdStaffId;

	@AfterEach
	void cleanup() {
		if (createdStaffId != null) {
			jdbcTemplate.update("DELETE FROM audit_logs WHERE staff_user_id = ?", createdStaffId);
		}
		if (createdEventId != null) {
			jdbcTemplate.update("DELETE FROM registrations WHERE event_id = ?", createdEventId);
			eventRepository.deleteById(createdEventId);
		}
		if (createdStaffId != null) {
			staffUserRepository.deleteById(createdStaffId);
		}
		createdEventId = null;
		createdStaffId = null;
	}

	@Test
	void concurrentManualWaitlistPromotionPromotesOnlyEarliestAttendeeAndWritesOneAuditEntry() throws Exception {
		String organizerUsername = "m24.promote." + UUID.randomUUID();
		StaffUser organizer = staffUserRepository.saveAndFlush(new StaffUser(
				"M24 Organizer",
				organizerUsername,
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));
		createdStaffId = organizer.getId();

		Instant start = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);
		Event event = eventRepository.saveAndFlush(new Event(
				"Concurrent Promotion Event " + UUID.randomUUID(),
				"Single-spot waitlist promotion race test",
				"Cebu Hall",
				start,
				start.plus(2, ChronoUnit.HOURS),
				1,
				EventStatus.PUBLISHED));
		createdEventId = event.getId();

		Registration waiterOne = registrationRepository.saveAndFlush(Registration.waitlisted(
				event,
				"First Waiter",
				"first.waiter@example.test",
				"09171111111",
				"M24-W1-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));
		Registration waiterTwo = registrationRepository.saveAndFlush(Registration.waitlisted(
				event,
				"Second Waiter",
				"second.waiter@example.test",
				"09172222222",
				"M24-W2-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));

		Instant earlier = Instant.now().minus(10, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.MICROS);
		Instant later = Instant.now().minus(5, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.MICROS);
		jdbcTemplate.update(
				"UPDATE registrations SET registered_at = ? WHERE id = ?",
				Timestamp.from(earlier), waiterOne.getId());
		jdbcTemplate.update(
				"UPDATE registrations SET registered_at = ? WHERE id = ?",
				Timestamp.from(later), waiterTwo.getId());

		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch startLatch = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);

		try {
			Future<PromotionOutcome> first = executor.submit(
					() -> attemptPromotion(event.getId(), organizerUsername, ready, startLatch));
			Future<PromotionOutcome> second = executor.submit(
					() -> attemptPromotion(event.getId(), organizerUsername, ready, startLatch));

			assertTrue(ready.await(5, TimeUnit.SECONDS));
			startLatch.countDown();

			List<PromotionOutcome> outcomes = List.of(
					first.get(10, TimeUnit.SECONDS),
					second.get(10, TimeUnit.SECONDS));

			long succeeded = outcomes.stream().filter(PromotionOutcome::succeeded).count();
			long conflicted = outcomes.stream()
					.filter(outcome -> !outcome.succeeded() && outcome.status() == HttpStatus.CONFLICT)
					.count();
			assertEquals(1, succeeded);
			assertEquals(1, conflicted);
		} finally {
			executor.shutdownNow();
		}

		long activeCount = registrationRepository.countByEvent_IdAndStatusIn(
				event.getId(),
				RegistrationStatus.CAPACITY_STATUSES);
		assertEquals(1, activeCount);

		assertEquals(
				RegistrationStatus.CONFIRMED,
				registrationRepository.findById(waiterOne.getId()).orElseThrow().getStatus());
		assertEquals(
				RegistrationStatus.WAITLISTED,
				registrationRepository.findById(waiterTwo.getId()).orElseThrow().getStatus());

		List<AuditLog> promotionLogs = auditLogRepository.findRecentWithActor(PageRequest.of(0, 20)).stream()
				.filter(log -> log.getStaffUser().getId().equals(organizer.getId())
						&& log.getAction() == AuditAction.WAITLIST_PROMOTED)
				.toList();
		assertEquals(1, promotionLogs.size());
		assertEquals(waiterOne.getId(), promotionLogs.getFirst().getTargetId());
	}

	private PromotionOutcome attemptPromotion(
			Long eventId,
			String username,
			CountDownLatch ready,
			CountDownLatch startLatch) throws InterruptedException {
		ready.countDown();
		if (!startLatch.await(5, TimeUnit.SECONDS)) {
			throw new IllegalStateException("Concurrent waitlist promotion test did not start.");
		}
		SecurityContextHolder.getContext().setAuthentication(
				UsernamePasswordAuthenticationToken.authenticated(username, "n/a", List.of()));
		try {
			StaffRegistrationResponse response = staffEventService.promoteNextWaitlisted(eventId);
			return new PromotionOutcome(true, HttpStatus.OK, response.id());
		} catch (ApiException exception) {
			return new PromotionOutcome(false, exception.getStatus(), null);
		} finally {
			SecurityContextHolder.clearContext();
		}
	}

	private record PromotionOutcome(boolean succeeded, HttpStatus status, Long promotedId) {
	}
}
