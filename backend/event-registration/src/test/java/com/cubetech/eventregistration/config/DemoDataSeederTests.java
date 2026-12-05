package com.cubetech.eventregistration.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;

import com.cubetech.eventregistration.common.time.ApiTime;

import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class DemoDataSeederTests {

	private static final ZoneId MANILA = ZoneId.of("Asia/Manila");

	@Autowired
	private DemoDataSeeder demoDataSeeder;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private RegistrationRepository registrationRepository;

	@Autowired
	private StaffUserRepository staffUserRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private UserDetailsService userDetailsService;

	@Value("${app.seed.demo-staff-password:avante-demo-2026}")
	private String demoStaffPassword;

	@Test
	void preservesRequiredAssessmentSeedEventsAndFullSecondEvent() {
		Event meetup = eventRepository.findAllByTitle("Cebu Dev Meetup 2026").getFirst();
		assertTrue(meetup.getVenue().startsWith("Ayala Center Cebu, Function Room 2"));
		assertEquals(30, meetup.getCapacity());
		assertEquals(EventStatus.PUBLISHED, meetup.getStatus());
		assertEquals("+08:00", meetup.getStartsAt().atZone(MANILA).getOffset().getId());

		Event builders = eventRepository.findAllByTitle("Cebu Product Builders Night 2026").getFirst();
		long buildersRegistered = registrationRepository.countByEvent_IdAndStatusIn(
				builders.getId(),
				RegistrationStatus.CAPACITY_STATUSES);
		assertEquals(builders.getCapacity().longValue(), buildersRegistered);
	}

	@Test
	void seedsAllEightDemoEventsWithAccurateDistributionsAndIdempotency() {
		List<String> expectedTitles = List.of(
				"Cebu Dev Meetup 2026",
				"Cebu Product Builders Night 2026",
				"Cebu Cosplay & Anime Convention 2026",
				"Cebu Food & Culture Night",
				"Cebu Indie Music Sessions",
				"Cebu Community Sunrise Run",
				"Cebu Web Development Workshop",
				"Cebu Student Creators & Innovation Expo");

		for (String title : expectedTitles) {
			List<Event> matches = eventRepository.findAllByTitle(title);
			assertEquals(1, matches.size(), "Expected single demo event for " + title);
			Event event = matches.getFirst();
			long active = registrationRepository.countByEvent_IdAndStatusIn(
					event.getId(),
					RegistrationStatus.CAPACITY_STATUSES);
			assertTrue(active <= event.getCapacity(), "Capacity exceeded for " + title);
		}

		// Future events must not have CHECKED_IN registrations.
		for (String futureTitle : expectedTitles.subList(0, 6)) {
			Event future = eventRepository.findAllByTitle(futureTitle).getFirst();
			assertEquals(0L, registrationRepository.countByEvent_IdAndStatus(
					future.getId(), RegistrationStatus.CHECKED_IN));
		}

		// Ended events have past timestamps and exact CHECKED_IN / CONFIRMED / CANCELLED counts.
		Event workshop = eventRepository.findAllByTitle("Cebu Web Development Workshop").getFirst();
		assertTrue(workshop.getEndsAt().isBefore(Instant.now()));
		assertEquals(21L, registrationRepository.countByEvent_IdAndStatus(workshop.getId(), RegistrationStatus.CHECKED_IN));
		assertEquals(3L, registrationRepository.countByEvent_IdAndStatus(workshop.getId(), RegistrationStatus.CONFIRMED));
		assertEquals(2L, registrationRepository.countByEvent_IdAndStatus(workshop.getId(), RegistrationStatus.CANCELLED));

		Event expo = eventRepository.findAllByTitle("Cebu Student Creators & Innovation Expo").getFirst();
		assertTrue(expo.getEndsAt().isBefore(Instant.now()));
		assertEquals(27L, registrationRepository.countByEvent_IdAndStatus(expo.getId(), RegistrationStatus.CHECKED_IN));
		assertEquals(3L, registrationRepository.countByEvent_IdAndStatus(expo.getId(), RegistrationStatus.CONFIRMED));
		assertEquals(3L, registrationRepository.countByEvent_IdAndStatus(expo.getId(), RegistrationStatus.CANCELLED));

		long eventsBefore = eventRepository.count();
		long regsBefore = registrationRepository.count();
		demoDataSeeder.run(new DefaultApplicationArguments());
		assertEquals(eventsBefore, eventRepository.count());
		assertEquals(regsBefore, registrationRepository.count());
	}

	@Test
	void convertsCebuLocalTimesToExactInstantsIndependentOfDefaultTimezone() {
		TimeZone previous = TimeZone.getDefault();
		TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
		try {
			Instant dec20Evening = LocalDateTime.of(2026, 12, 20, 18, 0).atZone(MANILA).toInstant();
			assertEquals(Instant.parse("2026-12-20T10:00:00Z"), dec20Evening);

			Event cosplay = eventRepository.findAllByTitle("Cebu Cosplay & Anime Convention 2026").getFirst();
			assertEquals(Instant.parse("2026-12-14T02:00:00Z"), cosplay.getStartsAt());

			Instant dec28Morning = LocalDateTime.of(2026, 12, 28, 5, 30).atZone(MANILA).toInstant();
			assertEquals(Instant.parse("2026-12-27T21:30:00Z"), dec28Morning);
			assertEquals("+08:00", ApiTime.inManila(dec28Morning).getOffset().getId());

			assertTrue(ApiTime.hasStartedInManila(
					Instant.parse("2026-12-20T10:00:00Z"),
					Instant.parse("2026-12-20T10:00:00Z")));
			assertFalse(ApiTime.hasStartedInManila(
					Instant.parse("2026-12-20T10:00:00Z"),
					Instant.parse("2026-12-20T09:59:59Z")));
		} finally {
			TimeZone.setDefault(previous);
		}
	}

	@Test
	void reRunningSeederDoesNotOverwriteLegitimateStaffModifications() {
		Event meetup = eventRepository.findAllByTitle("Cebu Dev Meetup 2026").getFirst();
		meetup.updateDetails(
				meetup.getTitle(),
				"Updated description",
				"Edited Venue Hall",
				meetup.getStartsAt(),
				meetup.getEndsAt(),
				45);
		meetup.close();
		eventRepository.saveAndFlush(meetup);

		long countBefore = registrationRepository.countByEvent_Id(meetup.getId());
		demoDataSeeder.run(new DefaultApplicationArguments());

		Event afterRestart = eventRepository.findById(meetup.getId()).orElseThrow();
		assertEquals("Edited Venue Hall", afterRestart.getVenue());
		assertEquals(45, afterRestart.getCapacity());
		assertEquals(EventStatus.CLOSED, afterRestart.getStatus());
		assertEquals(countBefore, registrationRepository.countByEvent_Id(meetup.getId()));
	}

	@Test
	void upgradesOnlyPlaceholderDemoAttendeesIdempotentlyWhilePreservingMetadata() {
		Event meetup = eventRepository.findAllByTitle("Cebu Dev Meetup 2026").getFirst();
		StaffUser staff = staffUserRepository.saveAndFlush(new StaffUser(
				"Seeder Test Staff",
				"seeder.staff." + UUID.randomUUID(),
				new BCryptPasswordEncoder().encode("test-password"),
				"ORGANIZER"));
		Instant checkedInAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

		Registration placeholder = new Registration(
				meetup,
				"Demo Attendee 0099",
				"demo.event99.attendee099@example.test",
				"09171234567",
				"UPGRADE-1-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
		placeholder.checkIn(checkedInAt, staff);
		placeholder = registrationRepository.saveAndFlush(placeholder);

		Registration placeholderCustomEmail = registrationRepository.saveAndFlush(new Registration(
				meetup,
				"Demo Attendee 0100",
				"custom.kept@example.test",
				"09171234568",
				"UPGRADE-2-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));

		Registration realAttendee = registrationRepository.saveAndFlush(new Registration(
				meetup,
				"Maria Clara",
				"maria.clara@example.test",
				"09171234569",
				"KEEP-1-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()));

		Instant originalRegisteredAt = placeholder.getRegisteredAt();
		String originalTicketCode = placeholder.getTicketCode();

		demoDataSeeder.run(new DefaultApplicationArguments());

		Registration upgraded = registrationRepository.findById(placeholder.getId()).orElseThrow();
		assertFalse(upgraded.getFullName().startsWith("Demo Attendee "));
		assertFalse(upgraded.getEmail().startsWith("demo.event"));
		assertTrue(upgraded.getEmail().endsWith("@example.test"));
		assertEquals(originalTicketCode, upgraded.getTicketCode());
		assertEquals(meetup.getId(), upgraded.getEvent().getId());
		assertEquals(RegistrationStatus.CHECKED_IN, upgraded.getStatus());
		assertEquals(originalRegisteredAt, upgraded.getRegisteredAt());
		assertEquals(checkedInAt, upgraded.getCheckedInAt());
		assertEquals(staff.getId(), upgraded.getCheckedInBy().getId());

		Registration customEmailKept = registrationRepository.findById(placeholderCustomEmail.getId()).orElseThrow();
		assertFalse(customEmailKept.getFullName().startsWith("Demo Attendee "));
		assertEquals("custom.kept@example.test", customEmailKept.getEmail());

		Registration untouched = registrationRepository.findById(realAttendee.getId()).orElseThrow();
		assertEquals("Maria Clara", untouched.getFullName());
		assertEquals("maria.clara@example.test", untouched.getEmail());

		// Running again must be idempotent.
		String upgradedName = upgraded.getFullName();
		String upgradedEmail = upgraded.getEmail();
		demoDataSeeder.run(new DefaultApplicationArguments());
		Registration afterSecondRun = registrationRepository.findById(placeholder.getId()).orElseThrow();
		assertEquals(upgradedName, afterSecondRun.getFullName());
		assertEquals(upgradedEmail, afterSecondRun.getEmail());
	}

	@Test
	void seedsDemoOrganizerAndDoorStaffAccountsIdempotently() {
		long staffCountBefore = staffUserRepository.count();
		demoDataSeeder.run(new DefaultApplicationArguments());

		StaffUser organizer = staffUserRepository.findByUsername("demo.staff").orElseThrow();
		assertEquals("Demo Staff", organizer.getName());
		assertEquals("ORGANIZER", organizer.getRole());
		assertTrue(passwordEncoder.matches(
				demoStaffPassword,
				userDetailsService.loadUserByUsername("demo.staff").getPassword()));

		StaffUser doorStaff = staffUserRepository.findByUsername("demo.door").orElseThrow();
		assertEquals("Demo Door Staff", doorStaff.getName());
		assertEquals("DOOR_STAFF", doorStaff.getRole());
		assertTrue(passwordEncoder.matches(
				demoStaffPassword,
				userDetailsService.loadUserByUsername("demo.door").getPassword()));
		assertEquals(staffCountBefore, staffUserRepository.count());
	}
}
