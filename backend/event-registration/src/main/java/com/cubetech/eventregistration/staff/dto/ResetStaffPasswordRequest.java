package com.cubetech.eventregistration.staff.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetStaffPasswordRequest(
		@NotBlank(message = "New password is required.") @Size(min = 8, max = 100) String newPassword) {
}
