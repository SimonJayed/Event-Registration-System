package com.cubetech.eventregistration.config;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationService;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.registration.dto.RegistrationRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("prod")
@ConditionalOnProperty(name = "demo.seed.enabled", havingValue = "true")
public class ProductionDemoDataSeeder implements ApplicationRunner {

	private static final Logger LOGGER = LoggerFactory.getLogger(ProductionDemoDataSeeder.class);
	private static final ZoneId EVENT_ZONE = ZoneId.of("Asia/Manila");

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

	private static final List<ProdDemoEventSpec> PROD_DEMO_EVENTS = List.of(
			new ProdDemoEventSpec(
					"Cebu Dev Meetup 2026",
					"Connect with fellow developers, IT students, and technology enthusiasts at Cebu Dev Meetup 2026. "
							+ "Join discussions about software development, emerging technologies, and practical programming experiences.",
					"Ayala Center Cebu Function Room 2",
					at(2026, 12, 20, 18, 0),
					at(2026, 12, 20, 21, 0),
					30,
					12,
					0),
			new ProdDemoEventSpec(
					"Cebu Product Builders Night 2026",
					"Meet developers, designers, and aspiring founders interested in building useful digital products. "
							+ "Explore product design, UX, and MVP development with the local builder community.",
					"Cebu Business Park",
					at(2026, 12, 18, 18, 0),
					at(2026, 12, 18, 20, 0),
					20,
					20,
					2),
			new ProdDemoEventSpec(
					"Cebu Food & Culture Night",
					"Discover local flavors and celebrate Cebuano culture at this community food gathering.",
					"Sky Park, SM Seaside Cebu",
					at(2026, 12, 22, 16, 0),
					at(2026, 12, 22, 21, 0),
					80,
					10,
					0));

	private final EventRepository eventRepository;
	private final RegistrationRepository registrationRepository;
	private final RegistrationService registrationService;

	public ProductionDemoDataSeeder(
			EventRepository eventRepository,
			RegistrationRepository registrationRepository,
			RegistrationService registrationService) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
		this.registrationService = registrationService;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		for (ProdDemoEventSpec spec : PROD_DEMO_EVENTS) {
			seedEventIdempotently(spec);
		}
	}

	private void seedEventIdempotently(ProdDemoEventSpec spec) {
		if (spec.confirmedCount() > spec.capacity()) {
			throw new IllegalStateException("Confirmed seed count exceeds capacity for " + spec.title());
		}

		List<Event> existing = eventRepository.findAllByTitle(spec.title());
		Event event = existing.isEmpty()
				? eventRepository.saveAndFlush(new Event(
						spec.title(),
						spec.description(),
						spec.venue(),
						spec.startsAt(),
						spec.endsAt(),
						spec.capacity(),
						EventStatus.PUBLISHED))
				: existing.get(0);

		int totalTarget = spec.confirmedCount() + spec.waitlistedCount();
		long currentCount = registrationRepository.countByEvent_Id(event.getId());
		if (currentCount >= totalTarget) {
			return;
		}

		int added = 0;
		for (int sequence = 1; currentCount < totalTarget && sequence <= totalTarget * 2; sequence++) {
			String fullName = FICTIONAL_ATTENDEE_NAMES.get((sequence - 1) % FICTIONAL_ATTENDEE_NAMES.size());
			String slug = fullName.toLowerCase(Locale.ROOT).replace(' ', '.');
			String email = String.format(Locale.ROOT, "demo.%s.%d.%d@example.test", slug, event.getId(), sequence);
			if (registrationRepository.existsByEvent_IdAndEmail(event.getId(), email)) {
				continue;
			}
			long activeCount = registrationRepository.countByEvent_IdAndStatusIn(
					event.getId(),
					RegistrationStatus.CAPACITY_STATUSES);
			boolean allowWaitlist = activeCount >= event.getCapacity() || sequence > spec.confirmedCount();
			String mobile = String.format(Locale.ROOT, "09%09d", 180_000_000 + sequence);
			registrationService.seedRegistration(
					event.getId(),
					new RegistrationRequest(fullName, email, mobile),
					allowWaitlist);
			currentCount++;
			added++;
		}
		LOGGER.info("Seeded {} registrations for production demo event '{}' (total: {}).",
				added,
				spec.title(),
				currentCount);
	}

	private static Instant at(int year, int month, int day, int hour, int minute) {
		return LocalDateTime.of(year, month, day, hour, minute).atZone(EVENT_ZONE).toInstant();
	}

	private record ProdDemoEventSpec(
			String title,
			String description,
			String venue,
			Instant startsAt,
			Instant endsAt,
			int capacity,
			int confirmedCount,
			int waitlistedCount) {
	}
}
