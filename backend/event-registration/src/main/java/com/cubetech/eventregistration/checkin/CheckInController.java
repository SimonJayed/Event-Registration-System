package com.cubetech.eventregistration.checkin;

import com.cubetech.eventregistration.staff.dto.StaffRegistrationResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff/events")
public class CheckInController {

	private final CheckInService checkInService;

	public CheckInController(CheckInService checkInService) {
		this.checkInService = checkInService;
	}

	@PostMapping("/{eventId}/check-ins")
	public CheckInResponse checkIn(
			@PathVariable Long eventId,
			@Valid @RequestBody CheckInRequest request,
			Authentication authentication) {
		return checkInService.checkIn(eventId, request.ticketCode(), authentication.getName());
	}

	@PostMapping("/{eventId}/check-ins/undo")
	public StaffRegistrationResponse undoCheckIn(
			@PathVariable Long eventId,
			@Valid @RequestBody CheckInRequest request) {
		return checkInService.undoCheckIn(eventId, request.ticketCode());
	}
}
