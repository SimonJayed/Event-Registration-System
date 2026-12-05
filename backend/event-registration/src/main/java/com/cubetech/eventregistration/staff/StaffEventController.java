package com.cubetech.eventregistration.staff;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.cubetech.eventregistration.staff.dto.StaffEventRegistrationsResponse;
import com.cubetech.eventregistration.staff.dto.StaffEventRequest;
import com.cubetech.eventregistration.staff.dto.StaffEventResponse;
import com.cubetech.eventregistration.staff.dto.StaffRegistrationResponse;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

	@PostMapping
	public ResponseEntity<StaffEventResponse> createEvent(@Valid @RequestBody StaffEventRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(staffEventService.createEvent(request));
	}

	@PutMapping("/{eventId}")
	public StaffEventResponse updateEvent(
			@PathVariable Long eventId,
			@Valid @RequestBody StaffEventRequest request) {
		return staffEventService.updateEvent(eventId, request);
	}

	@PostMapping("/{eventId}/publish")
	public StaffEventResponse publishEvent(@PathVariable Long eventId) {
		return staffEventService.publishEvent(eventId);
	}

	@PostMapping("/{eventId}/close")
	public StaffEventResponse closeEvent(@PathVariable Long eventId) {
		return staffEventService.closeEvent(eventId);
	}

	@GetMapping("/{eventId}/registrations")
	public StaffEventRegistrationsResponse listRegistrations(
			@PathVariable Long eventId,
			@RequestParam(required = false) String search) {
		return staffEventService.listRegistrations(eventId, search);
	}

	@PostMapping("/{eventId}/registrations/{registrationId}/cancel")
	public StaffRegistrationResponse cancelRegistration(
			@PathVariable Long eventId,
			@PathVariable Long registrationId) {
		return staffEventService.cancelRegistration(eventId, registrationId);
	}

	@PostMapping("/{eventId}/waitlist/promote")
	public StaffRegistrationResponse promoteNextWaitlisted(@PathVariable Long eventId) {
		return staffEventService.promoteNextWaitlisted(eventId);
	}

	@GetMapping("/{eventId}/registrations/export")
	public ResponseEntity<byte[]> exportRegistrations(
			@PathVariable Long eventId,
			@RequestParam(required = false) String search) {
		byte[] csvBytes = staffEventService.exportRegistrationsCsv(eventId, search).getBytes(StandardCharsets.UTF_8);
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
		headers.setContentDisposition(ContentDisposition.attachment()
				.filename("event-" + eventId + "-attendees.csv")
				.build());
		return new ResponseEntity<>(csvBytes, headers, HttpStatus.OK);
	}
}
