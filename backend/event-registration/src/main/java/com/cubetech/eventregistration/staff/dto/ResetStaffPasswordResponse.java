package com.cubetech.eventregistration.staff.dto;

public record ResetStaffPasswordResponse(
		Long userId,
		String username,
		String name,
		String temporaryPassword) {
}
