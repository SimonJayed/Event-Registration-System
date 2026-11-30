package com.cubetech.eventregistration.staff.dto;

import java.time.OffsetDateTime;

import com.cubetech.eventregistration.common.time.ApiTime;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationStatus;

public record StaffRegistrationResponse(
		Long id,
		String fullName,
		String email,
		String mobile,
		String ticketCode,
		OffsetDateTime registeredAt,
		RegistrationStatus status,
		OffsetDateTime checkedInAt) {

	public static StaffRegistrationResponse from(Registration registration) {
		return new StaffRegistrationResponse(
				registration.getId(),
				registration.getFullName(),
				registration.getEmail(),
				registration.getMobile(),
				registration.getTicketCode(),
				ApiTime.inManila(registration.getRegisteredAt()),
				registration.getStatus(),
				registration.getCheckedInAt() == null ? null : ApiTime.inManila(registration.getCheckedInAt()));
	}
}
