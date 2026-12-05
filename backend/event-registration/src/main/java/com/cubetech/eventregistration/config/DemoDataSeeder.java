package com.cubetech.eventregistration.config;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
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
	private static final String DEMO_DOOR_STAFF_USERNAME = "demo.door";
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

	private static final List<DemoEventSpec> DEMO_EVENTS = List.of(
			new DemoEventSpec(
					"Cebu Dev Meetup 2026",
					"Connect with fellow developers, IT students, and technology enthusiasts at Cebu Dev Meetup 2026. "
							+ "Join discussions about software development, emerging technologies, and practical programming experiences. "
							+ "Share your current projects, exchange ideas, and learn from other members of the developer community. "
							+ "Whether you're a beginner or an experienced developer, there's something to take away from the gathering.",
					"Ayala Center Cebu",
					at(2026, 12, 20, 18, 0),
					at(2026, 12, 20, 21, 0),
					30,
					0,
					12,
					0),
			new DemoEventSpec(
					"Cebu Product Builders Night 2026",
					"Meet developers, designers, and aspiring founders interested in building useful digital products. "
							+ "Explore discussions about product design, user experience, MVP development, and the challenges of turning ideas into working applications. "
							+ "Share your projects and learn from the experiences of other builders. "
							+ "Connect with people who enjoy creating and improving digital products.",
					"Cebu Business Park",
					at(2026, 12, 18, 18, 0),
					at(2026, 12, 18, 20, 0),
					20,
					0,
					20,
					0),
			new DemoEventSpec(
					"Cebu Cosplay & Anime Convention 2026",
					"Celebrate anime, gaming, cosplay, and pop culture with fellow fans and creators. "
							+ "Enjoy cosplay competitions, artist booths, merchandise stalls, fan meetups, and live performances throughout the event. "
							+ "Discover independent artists, meet fellow enthusiasts, and showcase your favorite characters. "
							+ "Whether you're cosplaying or simply attending as a fan, there's plenty to explore and enjoy. "
							+ "This is fictional demonstration data inspired by real Cebu cosplay conventions. Do not represent it as an actual announced event.",
					"SM Seaside City Cebu",
					at(2026, 12, 14, 10, 0),
					at(2026, 12, 14, 18, 0),
					120,
					0,
					86,
					0),
			new DemoEventSpec(
					"Cebu Food & Culture Night",
					"Discover local flavors and celebrate Cebuano culture at this community food gathering. "
							+ "Explore food stalls featuring Filipino favorites, local specialties, snacks, and refreshments. "
							+ "Enjoy cultural performances and activities while connecting with fellow visitors and local vendors. "
							+ "Bring your friends and family for an evening of food, entertainment, and community. "
							+ "This is fictional demonstration data, not an actual announced SM Seaside event.",
					"Sky Park, SM Seaside Cebu",
					at(2026, 12, 22, 16, 0),
					at(2026, 12, 22, 21, 0),
					80,
					0,
					52,
					0),
			new DemoEventSpec(
					"Cebu Indie Music Sessions",
					"Discover emerging local musicians and enjoy an evening of independent music performances. "
							+ "Experience acoustic sets, local bands, and original compositions from aspiring and established performers. "
							+ "Meet fellow music enthusiasts and support Cebu's independent music community. "
							+ "Whether you're a casual listener or a passionate music fan, enjoy a night of live performances and new discoveries. "
							+ "This is fictional demonstration data. The venue is a fictional designation.",
					"Community Performance Hall",
					at(2026, 12, 26, 18, 0),
					at(2026, 12, 26, 22, 0),
					60,
					0,
					45,
					0),
			new DemoEventSpec(
					"Cebu Community Sunrise Run",
					"Start your morning with a refreshing community running event open to beginners and experienced runners. "
							+ "Join the group warm-up before enjoying a morning run with fellow fitness enthusiasts. "
							+ "Participate at your own pace and focus on movement, personal progress, and having fun. "
							+ "Finish the morning with a cool-down session and an opportunity to connect with the local running community. "
							+ "This is fictional demonstration data. The venue is a fictional designation.",
					"Activity Grounds, Cebu Business Park",
					at(2026, 12, 28, 5, 30),
					at(2026, 12, 28, 8, 0),
					100,
					0,
					67,
					0),
			new DemoEventSpec(
					"Cebu Web Development Workshop",
					"Explore the fundamentals of modern web development through practical discussions and guided activities. "
							+ "Learn how frontend interfaces, backend services, APIs, and databases work together to create web applications. "
							+ "Participate in development exercises and discuss common challenges faced by aspiring developers. "
							+ "This workshop provides an opportunity to strengthen your technical foundations and learn from fellow participants.",
					"Training Room 1",
					at(2026, 11, 15, 9, 0),
					at(2026, 11, 15, 12, 0),
					30,
					21,
					3,
					2),
			new DemoEventSpec(
					"Cebu Student Creators & Innovation Expo",
					"Celebrate student creativity through a showcase of digital art, original characters, software projects, and innovative ideas. "
							+ "Explore the work of fellow students and discover how technology and artistic expression come together. "
							+ "Meet creators, exchange feedback, and learn about the inspiration behind their projects. "
							+ "Connect with other students who share your interests in art, design, and technology. "
							+ "This is fictional demonstration data. The venue is a fictional designation.",
					"Student Innovation Hall",
					at(2026, 11, 28, 13, 0),
					at(2026, 11, 28, 17, 0),
					35,
					27,
					3,
					3));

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

		StaffUser demoStaff = ensureDemoAccount("Demo Staff", DEMO_STAFF_USERNAME, "ORGANIZER");
		ensureDemoAccount("Demo Door Staff", DEMO_DOOR_STAFF_USERNAME, "DOOR_STAFF");
		for (DemoEventSpec spec : DEMO_EVENTS) {
			seedEventIfAbsent(spec, demoStaff);
		}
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

	private void seedEventIfAbsent(DemoEventSpec spec, StaffUser demoStaff) {
		if (!eventRepository.findAllByTitle(spec.title()).isEmpty()) {
			return;
		}
		if (spec.checkedInCount() + spec.confirmedCount() > spec.capacity()) {
			throw new IllegalStateException("Seeded active registrations exceed capacity for " + spec.title());
		}

		Event event = eventRepository.save(new Event(
				spec.title(),
				spec.description(),
				spec.venue(),
				spec.startsAt(),
				spec.endsAt(),
				spec.capacity(),
				EventStatus.PUBLISHED));
		seedInitialRegistrations(event, spec, demoStaff);
	}

	private void seedInitialRegistrations(Event event, DemoEventSpec spec, StaffUser demoStaff) {
		long eventId = event.getId();
		long existingCount = registrationRepository.countByEvent_Id(eventId);
		int totalTarget = spec.checkedInCount() + spec.confirmedCount() + spec.cancelledCount();
		if (existingCount >= totalTarget) {
			return;
		}

		int created = 0;
		for (int sequence = 1; existingCount + created < totalTarget; sequence++) {
			String fullName = FICTIONAL_ATTENDEE_NAMES.get((sequence - 1) % FICTIONAL_ATTENDEE_NAMES.size());
			String slug = fullName.toLowerCase(Locale.ROOT).replace(' ', '.');
			String email = String.format(Locale.ROOT, "%s.%d.%d@example.com", slug, eventId, sequence);
			String ticketCode = String.format(Locale.ROOT, "DEMO-EVENT-%d-%04d", eventId, sequence);
			if (registrationRepository.existsByEvent_IdAndEmail(eventId, email)
					|| registrationRepository.existsByTicketCode(ticketCode)) {
				continue;
			}

			String mobile = String.format(Locale.ROOT, "09%09d", 170_000_000 + sequence);
			Registration registration = new Registration(event, fullName, email, mobile, ticketCode);
			if (created < spec.checkedInCount()) {
				Instant checkedInAt = spec.startsAt()
						.plus(10L + created, ChronoUnit.MINUTES)
						.truncatedTo(ChronoUnit.MICROS);
				registration.checkIn(checkedInAt, demoStaff);
			} else if (created >= spec.checkedInCount() + spec.confirmedCount()) {
				registration.cancel();
			}
			registrationRepository.save(registration);
			created++;
		}
	}

	private StaffUser ensureDemoAccount(String name, String username, String role) {
		return staffUserRepository.findByUsername(username)
				.orElseGet(() -> staffUserRepository.save(new StaffUser(
						name,
						username,
						passwordEncoder.encode(demoStaffPassword),
						role)));
	}

	private static Instant at(int year, int month, int day, int hour, int minute) {
		return LocalDateTime.of(year, month, day, hour, minute).atZone(EVENT_ZONE).toInstant();
	}

	private record DemoEventSpec(
			String title,
			String description,
			String venue,
			Instant startsAt,
			Instant endsAt,
			int capacity,
			int checkedInCount,
			int confirmedCount,
			int cancelledCount) {
	}
}
