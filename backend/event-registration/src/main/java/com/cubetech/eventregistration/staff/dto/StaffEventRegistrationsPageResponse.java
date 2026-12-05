package com.cubetech.eventregistration.staff.dto;

import java.util.List;

public record StaffEventRegistrationsPageResponse(
		StaffEventRegistrationsResponse.EventSummary event,
		StaffEventRegistrationsResponse.Totals totals,
		List<StaffRegistrationResponse> items,
		int page,
		int size,
		long totalItems,
		int totalPages) {
}
