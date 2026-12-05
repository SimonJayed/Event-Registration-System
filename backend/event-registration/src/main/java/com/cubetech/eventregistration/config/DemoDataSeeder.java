package com.cubetech.eventregistration.config;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("!prod")
public class DemoDataSeeder implements ApplicationRunner {

	private static final ZoneId EVENT_ZONE = ZoneId.of("Asia/Manila");
	private static final String DEMO_STAFF_USERNAME = "demo.staff";
	private static final String CEBU_MEETUP_TITLE = "Cebu Dev Meetup 2026";
	private static final String CEBU_MEETUP_VENUE = "Ayala Center Cebu, Function Room 2";
	private static final String BUILDERS_EVENT_TITLE = "Cebu Product Builders Night 2026";
	private static final String BUILDERS_EVENT_VENUE = "Cebu IT Park, 8th Floor Conference Hall";
	private static final int CEBU_MEETUP_CAPACITY = 30;
	private static final int BUILDERS_EVENT_CAPACITY = 20;
	private static final int CEBU_MEETUP_DEMO_REGISTRATIONS = 3;
	private static final String PLACEHOLDER_NAME_PREFIX = "Demo Attendee ";
	private static final List<String> FICTIONAL_ATTENDEE_NAMES = List.of(
			"Andrea Santos",
			"Miguel Reyes",
			"Camille Villanueva",
			"Rafael Mendoza",
			"Bea Dela Cruz",
			"Paolo Bautista",
			"Clarisse Tan",
			"Gabriel Lim",
			"Patricia Navarro",
			"Marco Fernandez",
			"Denise Aquino",
			"Lorenzo Ramos",
			"Hannah Castillo",
			"Joaquin Morales",
			"Sofia Mercado",
			"Daniel Soriano",
			"Katrina Ocampo",
			"Nathaniel Cruz",
			"Bianca Flores",
			"Ethan Gonzales");

	private final EventRepository eventRepository;
	private final RegistrationRepository registrationRepository;
	private final StaffUserRepository staffUserRepository;
	private final PasswordEncoder passwordEncoder;
	private final String demoStaffPassword;

	public DemoDataSeeder(
			EventRepository eventRepository,
			RegistrationRepository registrationRepository,
			StaffUserRepository staffUserRepository,
			PasswordEncoder passwordEncoder,
			@Value("${app.seed.demo-staff-password}") String demoStaffPassword) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
		this.staffUserRepository = staffUserRepository;
		this.passwordEncoder = passwordEncoder;
		this.demoStaffPassword = demoStaffPassword;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (demoStaffPassword.isBlank()) {
			throw new IllegalStateException("The demo staff password must not be blank.");
		}

		seedEventIfAbsent(
				CEBU_MEETUP_TITLE,
				"Community meetup for software developers in Cebu.",
				CEBU_MEETUP_VENUE,
				at(2026, 12, 5, 18, 0),
				at(2026, 12, 6, 18, 0),
				CEBU_MEETUP_CAPACITY,
				CEBU_MEETUP_DEMO_REGISTRATIONS);
		seedEventIfAbsent(
				BUILDERS_EVENT_TITLE,
				"An evening for Cebu's product builders and technology community.",
				BUILDERS_EVENT_VENUE,
				at(2026, 12, 12, 18, 30),
				at(2026, 12, 12, 21, 0),
				BUILDERS_EVENT_CAPACITY,
				BUILDERS_EVENT_CAPACITY);
		ensureDemoStaffAccount();
		upgradePlaceholderDemoAttendees();
	}

	private void upgradePlaceholderDemoAttendees() {
		List<Registration> placeholders = registrationRepository
				.findAllByFullNameStartingWithOrderByIdAsc(PLACEHOLDER_NAME_PREFIX);
		for (int index = 0; index < placeholders.size(); index++) {
			Registration registration = placeholders.get(index);
			String newName = FICTIONAL_ATTENDEE_NAMES.get(index % FICTIONAL_ATTENDEE_NAMES.size());
			String currentEmail = registration.getEmail();
			String newEmail = currentEmail;
			if (currentEmail.startsWith("demo.event") && currentEmail.endsWith("@example.test")) {
				String slug = newName.toLowerCase(Locale.ROOT).replace(' ', '.');
				newEmail = slug + "." + registration.getEvent().getId() + "." + registration.getId() + "@example.test";
			}
			registration.updateContactIdentity(newName, newEmail);
		}
	}

	private void seedEventIfAbsent(
			String title,
			String description,
			String venue,
			Instant startsAt,
			Instant endsAt,
			int capacity,
			int initialRegistrations) {
		if (!eventRepository.findAllByTitle(title).isEmpty()) {
			return;
		}
		Event event = eventRepository.save(new Event(
				title,
				description,
				venue,
				startsAt,
				endsAt,
				capacity,
				EventStatus.PUBLISHED));
		seedInitialRegistrations(event, initialRegistrations);
	}

	private void seedInitialRegistrations(Event event, int targetCount) {
		long eventId = event.getId();
		long count = registrationRepository.countByEvent_Id(eventId);
		for (int sequence = 1; count < targetCount; sequence++) {
			String fullName = FICTIONAL_ATTENDEE_NAMES.get((sequence - 1) % FICTIONAL_ATTENDEE_NAMES.size());
			String slug = fullName.toLowerCase(Locale.ROOT).replace(' ', '.');
			String email = String.format(Locale.ROOT, "%s.%d.%d@example.test", slug, eventId, sequence);
			String ticketCode = String.format(Locale.ROOT, "DEMO-EVENT-%d-%04d", eventId, sequence);
			if (registrationRepository.existsByEvent_IdAndEmail(eventId, email)
					|| registrationRepository.existsByTicketCode(ticketCode)) {
				continue;
			}

			String mobile = String.format(Locale.ROOT, "09%09d", 170_000_000 + sequence);
			registrationRepository.save(new Registration(event, fullName, email, mobile, ticketCode));
			count++;
		}
	}

	private void ensureDemoStaffAccount() {
		if (staffUserRepository.findByUsername(DEMO_STAFF_USERNAME).isEmpty()) {
			staffUserRepository.save(new StaffUser(
					"Demo Staff",
					DEMO_STAFF_USERNAME,
					passwordEncoder.encode(demoStaffPassword),
					"STAFF"));
		}
	}

	private static Instant at(int year, int month, int day, int hour, int minute) {
		return LocalDateTime.of(year, month, day, hour, minute).atZone(EVENT_ZONE).toInstant();
	}
}
