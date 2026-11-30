package com.cubetech.eventregistration.ticket.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TicketLookupRequest(
		@NotBlank(message = "Ticket code is required.")
		@Size(max = 64, message = "Ticket code must be 64 characters or fewer.")
		String ticketCode,

		@Email(message = "Enter a valid email address.")
		@Size(max = 255, message = "Email must be 255 characters or fewer.")
		String email,

		@Pattern(regexp = "^09[0-9]{9}$", message = "Enter an 11-digit Philippine mobile number starting with 09.")
		String mobile) {

	public TicketLookupRequest {
		ticketCode = ticketCode == null ? null : ticketCode.strip();
		email = email == null ? null : email.strip();
	}

	@AssertTrue(message = "Provide exactly one of email or mobile.")
	public boolean isExactlyOneContactMethod() {
		boolean hasEmail = email != null && !email.isBlank();
		boolean hasMobile = mobile != null && !mobile.isBlank();
		return hasEmail != hasMobile;
	}
}
