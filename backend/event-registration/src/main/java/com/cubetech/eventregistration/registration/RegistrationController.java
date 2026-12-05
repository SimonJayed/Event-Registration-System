package com.cubetech.eventregistration.registration;

import com.cubetech.eventregistration.registration.dto.RegistrationRequest;
import com.cubetech.eventregistration.ticket.dto.TicketResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RegistrationController {

	private final RegistrationService registrationService;

	public RegistrationController(RegistrationService registrationService) {
		this.registrationService = registrationService;
	}

	@PostMapping("/api/events/{eventId}/registrations")
	public ResponseEntity<TicketResponse> register(
			@PathVariable Long eventId,
			@Valid @RequestBody RegistrationRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(registrationService.register(eventId, request));
	}

	@PostMapping("/api/events/{eventId}/waitlist")
	public ResponseEntity<TicketResponse> joinWaitlist(
			@PathVariable Long eventId,
			@Valid @RequestBody RegistrationRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(registrationService.joinWaitlist(eventId, request));
	}
}
