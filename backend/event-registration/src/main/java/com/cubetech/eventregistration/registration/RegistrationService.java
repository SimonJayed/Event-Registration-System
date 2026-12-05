package com.cubetech.eventregistration.registration;

import java.security.SecureRandom;
import java.util.Locale;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.common.time.ApiTime;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.event.EventStatus;
import com.cubetech.eventregistration.notification.NotificationType;
import com.cubetech.eventregistration.notification.RegistrationNotificationEvent;
import com.cubetech.eventregistration.registration.dto.RegistrationRequest;
import com.cubetech.eventregistration.ticket.dto.TicketResponse;
import org.springframework.context.ApplicationEventPublisher;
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
	private final ApplicationEventPublisher eventPublisher;
	private final SecureRandom secureRandom = new SecureRandom();

	public RegistrationService(
			EventRepository eventRepository,
			RegistrationRepository registrationRepository,
			ApplicationEventPublisher eventPublisher) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
		this.eventPublisher = eventPublisher;
	}

	@Transactional
	public TicketResponse register(Long eventId, RegistrationRequest request) {
		return createRegistration(eventId, request, false, true);
	}

	@Transactional
	public TicketResponse joinWaitlist(Long eventId, RegistrationRequest request) {
		return createRegistration(eventId, request, true, true);
	}

	@Transactional
	public TicketResponse seedRegistration(Long eventId, RegistrationRequest request, boolean allowWaitlist) {
		return createRegistration(eventId, request, allowWaitlist, false);
	}

	private TicketResponse createRegistration(
			Long eventId,
			RegistrationRequest request,
			boolean allowWaitlist,
			boolean publishNotification) {
		Event event = eventRepository.findByIdAndStatusForUpdate(eventId, EventStatus.PUBLISHED)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EVENT_NOT_FOUND", "Event not found."));

		if (ApiTime.hasStartedInManila(event.getStartsAt())) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"EVENT_ALREADY_STARTED",
					"Registration is closed because this event has already started.");
		}

		String email = request.email().strip().toLowerCase(Locale.ROOT);
		if (registrationRepository.existsByEvent_IdAndEmailAndStatusIn(
				eventId,
				email,
				RegistrationStatus.ACTIVE_STATUSES)) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"DUPLICATE_REGISTRATION",
					"You are already registered for this event.");
		}

		long registeredCount = registrationRepository.countByEvent_IdAndStatusIn(
				eventId,
				RegistrationStatus.CAPACITY_STATUSES);
		boolean eventFull = registeredCount >= event.getCapacity();
		if (eventFull && !allowWaitlist) {
			throw new ApiException(HttpStatus.CONFLICT, "EVENT_FULL", "This event is full.");
		}

		String fullName = request.fullName().strip();
		String ticketCode = generateUniqueTicketCode();
		Registration registration = eventFull
				? Registration.waitlisted(event, fullName, email, request.mobile(), ticketCode)
				: new Registration(event, fullName, email, request.mobile(), ticketCode);
		Registration saved = registrationRepository.saveAndFlush(registration);
		if (saved.getStatus() == RegistrationStatus.WAITLISTED) {
			int position = Math.toIntExact(registrationRepository.countWaitlistedAhead(
					eventId,
					saved.getRegisteredAt(),
					saved.getId())) + 1;
			if (publishNotification) {
				eventPublisher.publishEvent(
						RegistrationNotificationEvent.of(saved, NotificationType.WAITLISTED, position));
			}
			return TicketResponse.from(saved, position);
		}
		if (publishNotification) {
			eventPublisher.publishEvent(
					RegistrationNotificationEvent.of(saved, NotificationType.CONFIRMED, null));
		}
		return TicketResponse.from(saved);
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
