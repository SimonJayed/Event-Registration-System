package com.cubetech.eventregistration.registration.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegistrationRequest(
		@NotBlank(message = "Full name is required.")
		@Size(max = 150, message = "Full name must be 150 characters or fewer.")
		String fullName,

		@NotBlank(message = "Email is required.")
		@Email(message = "Enter a valid email address.")
		@Size(max = 255, message = "Email must be 255 characters or fewer.")
		String email,

		@NotBlank(message = "Mobile number is required.")
		@Pattern(regexp = "^09[0-9]{9}$", message = "Enter an 11-digit Philippine mobile number starting with 09.")
		String mobile) {

	public RegistrationRequest {
		fullName = fullName == null ? null : fullName.strip();
		email = email == null ? null : email.strip();
	}
}
