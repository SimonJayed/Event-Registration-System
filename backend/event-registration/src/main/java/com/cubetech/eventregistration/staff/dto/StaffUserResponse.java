package com.cubetech.eventregistration.staff.dto;

import java.time.Instant;

import com.cubetech.eventregistration.staff.StaffUser;

public record StaffUserResponse(
		Long id,
		String name,
		String username,
		String role,
		Instant createdAt) {

	public static StaffUserResponse from(StaffUser staffUser) {
		return new StaffUserResponse(
				staffUser.getId(),
				staffUser.getName(),
				staffUser.getUsername(),
				staffUser.getRole(),
				staffUser.getCreatedAt());
	}
}
