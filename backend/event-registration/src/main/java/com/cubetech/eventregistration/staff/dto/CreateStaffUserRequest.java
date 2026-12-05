package com.cubetech.eventregistration.staff.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateStaffUserRequest(
		@NotBlank(message = "Name is required.") @Size(max = 150) String name,
		@NotBlank(message = "Username is required.") @Size(max = 100) String username,
		@NotBlank(message = "Password is required.") @Size(min = 8, max = 100) String password,
		@NotBlank(message = "Role is required.") String role) {
}
