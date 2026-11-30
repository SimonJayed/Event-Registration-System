package com.cubetech.eventregistration.config;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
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

		Event cebuMeetup = getOrCreateEvent(
				CEBU_MEETUP_TITLE,
				"Community meetup for software developers in Cebu.",
				CEBU_MEETUP_VENUE,
				at(2026, 12, 5, 9, 0),
				at(2026, 12, 5, 17, 0),
				CEBU_MEETUP_CAPACITY);
		Event buildersEvent = getOrCreateEvent(
				BUILDERS_EVENT_TITLE,
				"An evening for Cebu's product builders and technology community.",
				BUILDERS_EVENT_VENUE,
				at(2026, 12, 12, 18, 30),
				at(2026, 12, 12, 21, 0),
				BUILDERS_EVENT_CAPACITY);

		ensureRegistrationCount(cebuMeetup, CEBU_MEETUP_DEMO_REGISTRATIONS);
		ensureRegistrationCount(buildersEvent, BUILDERS_EVENT_CAPACITY);
		ensureDemoStaffAccount();
	}

	private Event getOrCreateEvent(String title, String description, String venue, Instant startsAt, Instant endsAt,
			int capacity) {
		List<Event> matches = eventRepository.findAllByTitle(title);
		if (matches.size() > 1) {
			throw new IllegalStateException("Multiple events already use the seeded title: " + title);
		}

		if (matches.isEmpty()) {
			return eventRepository.save(new Event(title, description, venue, startsAt, endsAt, capacity,
					EventStatus.PUBLISHED));
		}

		Event event = matches.get(0);
		if (!Objects.equals(event.getVenue(), venue)
				|| !Objects.equals(event.getStartsAt(), startsAt)
				|| !Objects.equals(event.getEndsAt(), endsAt)
				|| !Objects.equals(event.getCapacity(), capacity)
				|| event.getStatus() != EventStatus.PUBLISHED) {
			throw new IllegalStateException("Existing event conflicts with the demo seed definition: " + title);
		}
		return event;
	}

	private void ensureRegistrationCount(Event event, int targetCount) {
		long eventId = event.getId();
		long count = registrationRepository.countByEvent_Id(eventId);
		if (count > event.getCapacity()) {
			throw new IllegalStateException("Existing registrations exceed capacity for event: " + event.getTitle());
		}

		for (int sequence = 1; count < targetCount; sequence++) {
			String email = String.format(Locale.ROOT, "demo.event%d.attendee%03d@example.test", eventId, sequence);
			String ticketCode = String.format(Locale.ROOT, "DEMO-EVENT-%d-%04d", eventId, sequence);
			if (registrationRepository.existsByEvent_IdAndEmail(eventId, email)
					|| registrationRepository.existsByTicketCode(ticketCode)) {
				continue;
			}

			String fullName = String.format(Locale.ROOT, "Demo Attendee %04d", sequence);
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
