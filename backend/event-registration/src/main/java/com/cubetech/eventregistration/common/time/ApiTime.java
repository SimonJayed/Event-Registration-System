package com.cubetech.eventregistration.common.time;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public final class ApiTime {

	private static final ZoneId EVENT_ZONE = ZoneId.of("Asia/Manila");

	private ApiTime() {
	}

	public static OffsetDateTime inManila(Instant instant) {
		return instant.atZone(EVENT_ZONE).toOffsetDateTime();
	}
}
