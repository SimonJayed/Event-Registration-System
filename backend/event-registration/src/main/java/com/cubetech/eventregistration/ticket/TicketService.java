package com.cubetech.eventregistration.ticket;

import java.util.Locale;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.ticket.dto.TicketLookupRequest;
import com.cubetech.eventregistration.ticket.dto.TicketResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketService {

	private final RegistrationRepository registrationRepository;

	public TicketService(RegistrationRepository registrationRepository) {
		this.registrationRepository = registrationRepository;
	}

	@Transactional(readOnly = true)
	public TicketResponse lookup(TicketLookupRequest request) {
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

		return TicketResponse.from(registration);
	}

	private static ApiException ticketNotFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "TICKET_NOT_FOUND", "Ticket not found");
	}
}
