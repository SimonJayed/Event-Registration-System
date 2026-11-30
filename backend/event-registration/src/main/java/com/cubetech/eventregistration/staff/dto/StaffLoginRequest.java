package com.cubetech.eventregistration.staff.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StaffLoginRequest(
		@NotBlank(message = "Username is required.")
		@Size(max = 100, message = "Username must be 100 characters or fewer.")
		String username,

		@NotBlank(message = "Password is required.")
		String password) {
}
