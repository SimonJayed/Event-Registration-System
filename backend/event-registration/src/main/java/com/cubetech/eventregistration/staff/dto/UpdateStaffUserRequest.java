package com.cubetech.eventregistration.staff.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateStaffUserRequest(
		@NotBlank(message = "Name is required.") @Size(max = 150) String name,
		@NotBlank(message = "Role is required.") String role) {
}
