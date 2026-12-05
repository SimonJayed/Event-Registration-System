package com.cubetech.eventregistration.notification;

import java.time.Instant;
import java.util.Locale;

import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.registration.Registration;

public record RegistrationNotificationEvent(
		Long registrationId,
		NotificationType type,
		String recipientEmail,
		String attendeeName,
		String eventTitle,
		String eventVenue,
		Instant eventStartsAt,
		Integer waitlistPosition) {

	public static RegistrationNotificationEvent of(
			Registration registration,
			NotificationType type,
			Integer waitlistPosition) {
		Event event = registration.getEvent();
		return new RegistrationNotificationEvent(
				registration.getId(),
				type,
				registration.getEmail().strip().toLowerCase(Locale.ROOT),
				registration.getFullName(),
				event.getTitle(),
				event.getVenue(),
				event.getStartsAt(),
				waitlistPosition);
	}
}
