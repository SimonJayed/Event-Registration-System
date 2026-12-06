package com.cubetech.eventregistration.staff.dto;

import com.cubetech.eventregistration.staff.StaffUser;

public record StaffProfileResponse(
		Long id,
		String name,
		String username,
		String role,
		boolean passwordChangeRequired) {

	public static StaffProfileResponse from(StaffUser staffUser) {
		return new StaffProfileResponse(
				staffUser.getId(),
				staffUser.getName(),
				staffUser.getUsername(),
				staffUser.getRole(),
				staffUser.isPasswordChangeRequired());
	}
}
