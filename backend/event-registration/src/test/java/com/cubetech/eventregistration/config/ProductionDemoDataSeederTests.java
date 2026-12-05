package com.cubetech.eventregistration.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.cubetech.eventregistration.audit.AuditLogRepository;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationService;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

@SpringBootTest
@ActiveProfiles("prod")
@TestPropertySource(properties = {
		"app.mail.enabled=true",
		"app.mail.api-token=test-seed-token",
		"app.mail.sender-email=no-reply@avante.test",
		"app.mail.sandbox=true",
		"app.mail.inbox-id=99999"
})
@Transactional
class ProductionDemoDataSeederTests {

	@TestConfiguration
	static class MockMailtrapConfig {

		private final RestClient.Builder builder = RestClient.builder();
		private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

		@Bean
		MockRestServiceServer seedMockMailtrapServer() {
			return server;
		}

		@Bean
		@Primary
		RestClient.Builder seedPrimaryRestClientBuilder() {
			return builder;
		}
	}

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private RegistrationRepository registrationRepository;

	@Autowired
	private RegistrationService registrationService;

	@Autowired
	private AuditLogRepository auditLogRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private MockRestServiceServer mockServer;

	@Test
	void conditionalPropertyActivatesOnlyWhenDemoSeedEnabledIsTrueInProd() {
		ApplicationContextRunner runner = new ApplicationContextRunner()
				.withUserConfiguration(ProductionDemoDataSeeder.class)
				.withBean(EventRepository.class, () -> mock(EventRepository.class))
				.withBean(RegistrationRepository.class, () -> mock(RegistrationRepository.class))
				.withBean(RegistrationService.class, () -> mock(RegistrationService.class));

		runner.withPropertyValues("spring.profiles.active=prod")
				.run(ctx -> assertFalse(ctx.containsBean("productionDemoDataSeeder")));

		runner.withPropertyValues("spring.profiles.active=prod", "demo.seed.enabled=false")
				.run(ctx -> assertFalse(ctx.containsBean("productionDemoDataSeeder")));

		runner.withPropertyValues("spring.profiles.active=prod", "demo.seed.enabled=true")
				.run(ctx -> assertTrue(ctx.containsBean("productionDemoDataSeeder")));
	}

	@Test
	void seedsRequiredEventsIsIdempotentAndTriggersNoEmailsOrFakeActivity() {
		mockServer.reset();
		jdbcTemplate.update("DELETE FROM registrations");
		jdbcTemplate.update("DELETE FROM events");

		long auditCountBefore = auditLogRepository.count();

		ProductionDemoDataSeeder seeder = new ProductionDemoDataSeeder(
				eventRepository,
				registrationRepository,
				registrationService);

		seeder.run(new DefaultApplicationArguments());

		Event meetup = eventRepository.findAllByTitle("Cebu Dev Meetup 2026").stream().findFirst().orElseThrow();
		assertEquals("Ayala Center Cebu Function Room 2", meetup.getVenue());
		assertEquals(30, meetup.getCapacity());
		assertEquals(12, registrationRepository.countByEvent_IdAndStatus(meetup.getId(), RegistrationStatus.CONFIRMED));
		assertEquals(0, registrationRepository.countByEvent_IdAndStatus(meetup.getId(), RegistrationStatus.CHECKED_IN));

		Event builders = eventRepository.findAllByTitle("Cebu Product Builders Night 2026").stream().findFirst().orElseThrow();
		assertEquals(20, builders.getCapacity());
		assertEquals(20, registrationRepository.countByEvent_IdAndStatus(builders.getId(), RegistrationStatus.CONFIRMED));
		assertEquals(2, registrationRepository.countByEvent_IdAndStatus(builders.getId(), RegistrationStatus.WAITLISTED));

		Event foodNight = eventRepository.findAllByTitle("Cebu Food & Culture Night").stream().findFirst().orElseThrow();
		assertEquals(80, foodNight.getCapacity());
		assertEquals(10, registrationRepository.countByEvent_IdAndStatus(foodNight.getId(), RegistrationStatus.CONFIRMED));

		// Re-running must be idempotent: no duplicate events or registrations.
		seeder.run(new DefaultApplicationArguments());
		assertEquals(1, eventRepository.findAllByTitle("Cebu Dev Meetup 2026").size());
		assertEquals(12, registrationRepository.countByEvent_Id(meetup.getId()));
		assertEquals(22, registrationRepository.countByEvent_Id(builders.getId()));
		assertEquals(10, registrationRepository.countByEvent_Id(foodNight.getId()));

		mockServer.verify();
		assertEquals(auditCountBefore, auditLogRepository.count());
	}

	@Test
	void topsUpPartiallySeededEventWithoutOverwritingExistingEventOrRegistrations() {
		mockServer.reset();
		jdbcTemplate.update("DELETE FROM registrations");
		jdbcTemplate.update("DELETE FROM events");

		Instant customStart = Instant.now().plus(5, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);
		Event existing = eventRepository.saveAndFlush(new Event(
				"Cebu Dev Meetup 2026",
				"Custom existing description",
				"Custom Existing Venue",
				customStart,
				customStart.plus(2, ChronoUnit.HOURS),
				30,
				EventStatus.PUBLISHED));

		registrationRepository.saveAndFlush(new Registration(
				existing, "Existing Attendee", "existing@example.test", "09170000001", "PROD-EXIST-1"));

		ProductionDemoDataSeeder seeder = new ProductionDemoDataSeeder(
				eventRepository,
				registrationRepository,
				registrationService);
		seeder.run(new DefaultApplicationArguments());

		Event after = eventRepository.findById(existing.getId()).orElseThrow();
		assertEquals("Custom Existing Venue", after.getVenue());
		assertEquals(12, registrationRepository.countByEvent_Id(after.getId()));
		assertTrue(registrationRepository.existsByEvent_IdAndEmail(after.getId(), "existing@example.test"));
		mockServer.verify();
	}
}
