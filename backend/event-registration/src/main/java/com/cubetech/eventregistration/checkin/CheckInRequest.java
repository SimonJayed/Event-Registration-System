package com.cubetech.eventregistration.checkin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CheckInRequest(
		@NotBlank(message = "Ticket code is required.")
		@Size(max = 64, message = "Ticket code must be 64 characters or fewer.")
		String ticketCode) {
}
