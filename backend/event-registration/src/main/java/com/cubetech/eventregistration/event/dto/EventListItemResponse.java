package com.cubetech.eventregistration.event.dto;

import java.time.OffsetDateTime;

import com.cubetech.eventregistration.event.EventLifecycle;
import com.cubetech.eventregistration.event.EventStatus;

public record EventListItemResponse(
		Long id,
		String title,
		String venue,
		OffsetDateTime startsAt,
		OffsetDateTime endsAt,
		Integer capacity,
		long registeredCount,
		long spotsLeft,
		EventStatus status,
		EventLifecycle lifecycle) {
}
