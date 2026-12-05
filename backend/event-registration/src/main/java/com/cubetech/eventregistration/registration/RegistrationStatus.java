package com.cubetech.eventregistration.registration;

import java.util.EnumSet;
import java.util.Set;

public enum RegistrationStatus {
	CONFIRMED,
	CHECKED_IN,
	WAITLISTED,
	CANCELLED;

	public static final Set<RegistrationStatus> CAPACITY_STATUSES = EnumSet.of(CONFIRMED, CHECKED_IN);
	public static final Set<RegistrationStatus> ACTIVE_STATUSES = EnumSet.of(CONFIRMED, CHECKED_IN, WAITLISTED);
}
