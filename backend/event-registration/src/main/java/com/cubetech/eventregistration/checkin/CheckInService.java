package com.cubetech.eventregistration.checkin;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.common.time.ApiTime;
import com.cubetech.eventregistration.registration.Registration;
import com.cubetech.eventregistration.registration.RegistrationRepository;
import com.cubetech.eventregistration.registration.RegistrationStatus;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import com.cubetech.eventregistration.staff.dto.StaffRegistrationResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckInService {

	private static final ZoneId EVENT_ZONE = ZoneId.of("Asia/Manila");

	private final RegistrationRepository registrationRepository;
	private final StaffUserRepository staffUserRepository;

	public CheckInService(
			RegistrationRepository registrationRepository,
			StaffUserRepository staffUserRepository) {
		this.registrationRepository = registrationRepository;
		this.staffUserRepository = staffUserRepository;
	}

	@Transactional
	public CheckInResponse checkIn(Long eventId, String ticketCode, String username) {
		Registration registration = registrationRepository
				.findByEventIdAndTicketCodeForUpdate(eventId, ticketCode)
				.orElse(null);
		if (registration == null) {
			return invalidTicket();
		}

		ZonedDateTime now = ZonedDateTime.now(EVENT_ZONE);
		if (!registration.getEvent().getStartsAt().atZone(EVENT_ZONE).toLocalDate().equals(now.toLocalDate())) {
			return invalidTicket();
		}

		if (registration.getStatus() == RegistrationStatus.CHECKED_IN) {
			return new CheckInResponse(
					CheckInResult.ALREADY_CHECKED_IN,
					registration.getFullName(),
					ApiTime.inManila(registration.getCheckedInAt()),
					null);
		}
		if (registration.getStatus() == RegistrationStatus.WAITLISTED) {
			return new CheckInResponse(
					CheckInResult.WAITLISTED,
					null,
					null,
					"On waitlist \u2014 not confirmed");
		}
		if (registration.getStatus() == RegistrationStatus.CANCELLED) {
			return new CheckInResponse(
					CheckInResult.CANCELLED,
					null,
					null,
					"Cancelled");
		}
		if (registration.getStatus() != RegistrationStatus.CONFIRMED) {
			return invalidTicket();
		}

		StaffUser staffUser = staffUserRepository.findByUsername(username)
				.orElseThrow(() -> new IllegalStateException("Authenticated staff account is unavailable."));
		registration.checkIn(now.toInstant().truncatedTo(ChronoUnit.MICROS), staffUser);
		return new CheckInResponse(
				CheckInResult.CHECKED_IN,
				registration.getFullName(),
				ApiTime.inManila(registration.getCheckedInAt()),
				null);
	}

	@Transactional
	public StaffRegistrationResponse undoCheckIn(Long eventId, String ticketCode) {
		Registration registration = registrationRepository
				.findByEventIdAndTicketCodeForUpdate(eventId, ticketCode)
				.orElseThrow(() -> new ApiException(
						HttpStatus.NOT_FOUND,
						"REGISTRATION_NOT_FOUND",
						"Registration not found."));
		if (registration.getStatus() != RegistrationStatus.CHECKED_IN) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"NOT_CHECKED_IN",
					"Only checked-in registrations can be undone.");
		}
		registration.undoCheckIn();
		return StaffRegistrationResponse.from(registrationRepository.saveAndFlush(registration));
	}

	private static CheckInResponse invalidTicket() {
		return new CheckInResponse(CheckInResult.INVALID_TICKET, null, null, "Invalid ticket");
	}
}
