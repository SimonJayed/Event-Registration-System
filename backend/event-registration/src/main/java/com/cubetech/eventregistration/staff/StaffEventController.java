package com.cubetech.eventregistration.staff;

import java.util.List;

import com.cubetech.eventregistration.staff.dto.StaffEventRegistrationsResponse;
import com.cubetech.eventregistration.staff.dto.StaffEventResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff/events")
public class StaffEventController {

	private final StaffEventService staffEventService;

	public StaffEventController(StaffEventService staffEventService) {
		this.staffEventService = staffEventService;
	}

	@GetMapping
	public List<StaffEventResponse> listEvents() {
		return staffEventService.listEvents();
	}

	@GetMapping("/{eventId}/registrations")
	public StaffEventRegistrationsResponse listRegistrations(
			@PathVariable Long eventId,
			@RequestParam(required = false) String search) {
		return staffEventService.listRegistrations(eventId, search);
	}
}
