package com.cubetech.eventregistration.event;

import java.time.Instant;

import com.cubetech.eventregistration.common.time.ApiTime;

public enum EventLifecycle {
	DRAFT,
	UPCOMING,
	ONGOING,
	ENDED,
	CLOSED;

	public static EventLifecycle of(EventStatus status, Instant startsAt, Instant endsAt) {
		return of(status, startsAt, endsAt, Instant.now());
	}

	public static EventLifecycle of(EventStatus status, Instant startsAt, Instant endsAt, Instant now) {
		if (status == EventStatus.DRAFT) {
			return DRAFT;
		}
		if (status == EventStatus.CLOSED) {
			return CLOSED;
		}
		if (!ApiTime.hasStartedInManila(startsAt, now)) {
			return UPCOMING;
		}
		if (!ApiTime.hasStartedInManila(endsAt, now)) {
			return ONGOING;
		}
		return ENDED;
	}
}
