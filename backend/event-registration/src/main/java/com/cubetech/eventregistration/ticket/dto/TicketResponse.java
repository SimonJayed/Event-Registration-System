package com.cubetech.eventregistration.ticket.dto;

import java.time.OffsetDateTime;

import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.common.time.ApiTime;

public record TicketResponse(
		String ticketCode,
		RegistrationStatus status,
		Attendee attendee,
		Event event) {

	public static TicketResponse from(Registration registration) {
		var event = registration.getEvent();
		return new TicketResponse(
				registration.getTicketCode(),
				registration.getStatus(),
				new Attendee(registration.getFullName(), registration.getEmail(), registration.getMobile()),
				new Event(
						event.getTitle(),
						event.getVenue(),
						ApiTime.inManila(event.getStartsAt()),
						ApiTime.inManila(event.getEndsAt())));
	}

	public record Attendee(String fullName, String email, String mobile) {
	}

	public record Event(String title, String venue, OffsetDateTime startsAt, OffsetDateTime endsAt) {
	}
}
