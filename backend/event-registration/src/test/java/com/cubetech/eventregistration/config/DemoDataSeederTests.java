package com.cubetech.eventregistration.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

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
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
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

	@Test
	void preservesRequiredAssessmentSeedEventsAndFullSecondEvent() {
		Event meetup = eventRepository.findAllByTitle("Cebu Dev Meetup 2026").getFirst();
		assertEquals("Ayala Center Cebu, Function Room 2", meetup.getVenue());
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
				"STAFF"));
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
}
