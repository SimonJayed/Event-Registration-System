package com.cubetech.eventregistration.checkin;

import java.time.OffsetDateTime;

public record CheckInResponse(
		CheckInResult result,
		String attendeeName,
		OffsetDateTime checkedInAt,
		String message) {
}
