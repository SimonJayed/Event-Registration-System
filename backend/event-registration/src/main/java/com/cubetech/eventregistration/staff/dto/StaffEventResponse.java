package com.cubetech.eventregistration.staff.dto;

import java.time.OffsetDateTime;

import com.cubetech.eventregistration.event.EventLifecycle;
import com.cubetech.eventregistration.event.EventStatus;

public record StaffEventResponse(
		Long id,
		String title,
		String description,
		String venue,
		OffsetDateTime startsAt,
		OffsetDateTime endsAt,
		Integer capacity,
		long registeredCount,
		long checkedInCount,
		long confirmedCount,
		long waitlistedCount,
		long cancelledCount,
		Long noShowCount,
		EventStatus status,
		EventLifecycle lifecycle) {
}
