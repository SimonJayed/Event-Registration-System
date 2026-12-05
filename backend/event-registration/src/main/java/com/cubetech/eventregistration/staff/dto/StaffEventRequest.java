package com.cubetech.eventregistration.staff.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StaffEventRequest(
		@NotBlank(message = "Title is required.")
		@Size(max = 150, message = "Title must be 150 characters or fewer.")
		String title,

		@Size(max = 5000, message = "Description must be 5000 characters or fewer.")
		String description,

		@NotBlank(message = "Venue is required.")
		@Size(max = 255, message = "Venue must be 255 characters or fewer.")
		String venue,

		@NotNull(message = "Start date and time are required.")
		OffsetDateTime startsAt,

		@NotNull(message = "End date and time are required.")
		OffsetDateTime endsAt,

		@NotNull(message = "Capacity is required.")
		@Min(value = 1, message = "Capacity must be at least 1.")
		Integer capacity) {

	public StaffEventRequest {
		title = title == null ? null : title.strip();
		description = description == null ? null : description.strip();
		venue = venue == null ? null : venue.strip();
	}

	@AssertTrue(message = "End date and time must be after start date and time.")
	public boolean isValidTimeRange() {
		if (startsAt == null || endsAt == null) {
			return true;
		}
		return endsAt.isAfter(startsAt);
	}
}
