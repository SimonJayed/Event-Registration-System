package com.cubetech.eventregistration.event;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "events")
public class Event {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "title", nullable = false, length = 150)
	private String title;

	@Column(name = "description", columnDefinition = "text")
	private String description;

	@Column(name = "venue", nullable = false, length = 255)
	private String venue;

	@Column(name = "starts_at", nullable = false)
	private Instant startsAt;

	@Column(name = "ends_at", nullable = false)
	private Instant endsAt;

	@Column(name = "capacity", nullable = false)
	private Integer capacity;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 30)
	private EventStatus status;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	public Event(String title, String description, String venue, Instant startsAt, Instant endsAt, Integer capacity,
			EventStatus status) {
		this.title = title;
		this.description = description;
		this.venue = venue;
		this.startsAt = startsAt;
		this.endsAt = endsAt;
		this.capacity = capacity;
		this.status = status;
	}

	protected Event() {
	}

	public Long getId() {
		return id;
	}

	public String getTitle() {
		return title;
	}

	public String getDescription() {
		return description;
	}

	public String getVenue() {
		return venue;
	}

	public Instant getStartsAt() {
		return startsAt;
	}

	public Instant getEndsAt() {
		return endsAt;
	}

	public Integer getCapacity() {
		return capacity;
	}

	public EventStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public void updateDetails(
			String title,
			String description,
			String venue,
			Instant startsAt,
			Instant endsAt,
			Integer capacity) {
		this.title = title;
		this.description = description;
		this.venue = venue;
		this.startsAt = startsAt;
		this.endsAt = endsAt;
		this.capacity = capacity;
	}

	public void publish() {
		if (status != EventStatus.DRAFT) {
			throw new IllegalStateException("Only draft events can be published.");
		}
		if (title == null || title.isBlank() || venue == null || venue.isBlank()
				|| startsAt == null || endsAt == null || !endsAt.isAfter(startsAt)
				|| capacity == null || capacity < 1) {
			throw new IllegalStateException("Event details must be valid before publishing.");
		}
		this.status = EventStatus.PUBLISHED;
	}

	public void close() {
		if (status != EventStatus.PUBLISHED) {
			throw new IllegalStateException("Only published events can be closed.");
		}
		this.status = EventStatus.CLOSED;
	}

	public void reopen() {
		if (status != EventStatus.CLOSED) {
			throw new IllegalStateException("Only closed events can be reopened.");
		}
		this.status = EventStatus.PUBLISHED;
	}
}
