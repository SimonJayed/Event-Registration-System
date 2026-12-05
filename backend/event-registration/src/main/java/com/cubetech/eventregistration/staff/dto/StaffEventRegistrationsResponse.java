package com.cubetech.eventregistration.staff.dto;

import java.util.List;

public record StaffEventRegistrationsResponse(
		EventSummary event,
		Totals totals,
		List<StaffRegistrationResponse> registrations) {

	public record EventSummary(Long id, String title, Integer capacity) {
	}

	public record Totals(long registered, long checkedIn, long waitlisted) {
	}
}
