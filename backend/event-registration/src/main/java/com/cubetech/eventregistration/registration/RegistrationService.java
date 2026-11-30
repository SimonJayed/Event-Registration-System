package com.cubetech.eventregistration.registration;

import java.security.SecureRandom;
import java.util.Locale;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.registration.dto.RegistrationRequest;
import com.cubetech.eventregistration.ticket.dto.TicketResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {

	private static final String TICKET_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
	private static final int TICKET_RANDOM_LENGTH = 12;
	private static final int MAX_TICKET_GENERATION_ATTEMPTS = 10;

	private final EventRepository eventRepository;
	private final RegistrationRepository registrationRepository;
	private final SecureRandom secureRandom = new SecureRandom();

	public RegistrationService(EventRepository eventRepository, RegistrationRepository registrationRepository) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
	}

	@Transactional
	public TicketResponse register(Long eventId, RegistrationRequest request) {
		Event event = eventRepository.findByIdAndStatusForUpdate(eventId, EventStatus.PUBLISHED)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));

		String email = request.email().strip().toLowerCase(Locale.ROOT);
		if (registrationRepository.existsByEvent_IdAndEmail(eventId, email)) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"DUPLICATE_REGISTRATION",
					"You are already registered for this event.");
		}

		long registeredCount = registrationRepository.countByEvent_IdAndStatus(eventId, RegistrationStatus.CONFIRMED)
				+ registrationRepository.countByEvent_IdAndStatus(eventId, RegistrationStatus.CHECKED_IN);
		if (registeredCount >= event.getCapacity()) {
			throw new ApiException(HttpStatus.CONFLICT, "EVENT_FULL", "This event is full.");
		}

		Registration registration = new Registration(
				event,
				request.fullName().strip(),
				email,
				request.mobile(),
				generateUniqueTicketCode());
		return TicketResponse.from(registrationRepository.save(registration));
	}

	private String generateUniqueTicketCode() {
		for (int attempt = 0; attempt < MAX_TICKET_GENERATION_ATTEMPTS; attempt++) {
			StringBuilder code = new StringBuilder("ERS-");
			for (int index = 0; index < TICKET_RANDOM_LENGTH; index++) {
				code.append(TICKET_ALPHABET.charAt(secureRandom.nextInt(TICKET_ALPHABET.length())));
			}
			String ticketCode = code.toString();
			if (!registrationRepository.existsByTicketCode(ticketCode)) {
				return ticketCode;
			}
		}
		throw new IllegalStateException("Could not generate a unique ticket code.");
	}
}
