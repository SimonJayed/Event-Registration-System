package com.cubetech.eventregistration.ticket;

import java.util.Locale;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.event.EventRepository;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.ticket.dto.TicketLookupRequest;
import com.cubetech.eventregistration.ticket.dto.TicketResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketService {

	private final EventRepository eventRepository;
	private final RegistrationRepository registrationRepository;

	public TicketService(EventRepository eventRepository, RegistrationRepository registrationRepository) {
		this.eventRepository = eventRepository;
		this.registrationRepository = registrationRepository;
	}

	@Transactional(readOnly = true)
	public TicketResponse lookup(TicketLookupRequest request) {
		Registration registration = findVerifiedRegistration(request);
		if (registration.getStatus() == RegistrationStatus.WAITLISTED) {
			int position = Math.toIntExact(registrationRepository.countWaitlistedAhead(
					registration.getEvent().getId(),
					registration.getRegisteredAt(),
					registration.getId())) + 1;
			return TicketResponse.from(registration, position);
		}
		return TicketResponse.from(registration);
	}

	@Transactional
	public TicketResponse cancel(TicketLookupRequest request) {
		Long eventId = registrationRepository.findEventIdByTicketCode(request.ticketCode())
				.orElseThrow(TicketService::ticketNotFound);
		Event event = eventRepository.findByIdForUpdate(eventId)
				.orElseThrow(TicketService::ticketNotFound);

		Registration registration = findVerifiedRegistration(request);
		if (registration.getStatus() == RegistrationStatus.CANCELLED) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"ALREADY_CANCELLED",
					"This registration is already cancelled.");
		}
		if (registration.getStatus() == RegistrationStatus.CHECKED_IN) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"CANNOT_CANCEL_CHECKED_IN",
					"Checked-in registrations cannot be cancelled.");
		}

		boolean freesCapacitySlot = registration.getStatus() == RegistrationStatus.CONFIRMED;
		registration.cancel();
		registrationRepository.saveAndFlush(registration);

		if (freesCapacitySlot) {
			long activeCapacityCount = registrationRepository.countByEvent_IdAndStatusIn(
					event.getId(),
					RegistrationStatus.CAPACITY_STATUSES);
			if (activeCapacityCount < event.getCapacity()) {
				registrationRepository
						.findFirstByEvent_IdAndStatusOrderByRegisteredAtAscIdAsc(
								event.getId(),
								RegistrationStatus.WAITLISTED)
						.ifPresent(Registration::promoteFromWaitlist);
			}
		}

		return TicketResponse.from(registration);
	}

	private Registration findVerifiedRegistration(TicketLookupRequest request) {
		Registration registration = registrationRepository.findByTicketCode(request.ticketCode())
				.orElseThrow(TicketService::ticketNotFound);

		boolean contactMatches;
		if (request.email() != null && !request.email().isBlank()) {
			contactMatches = registration.getEmail().equals(request.email().strip().toLowerCase(Locale.ROOT));
		} else {
			contactMatches = registration.getMobile().equals(request.mobile());
		}
		if (!contactMatches) {
			throw ticketNotFound();
		}
		return registration;
	}

	private static ApiException ticketNotFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "TICKET_NOT_FOUND", "Ticket not found");
	}
}
