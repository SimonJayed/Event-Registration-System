package com.cubetech.eventregistration.registration;

import java.time.Instant;

import com.cubetech.eventregistration.event.Event;
import com.cubetech.eventregistration.staff.StaffUser;
import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "registrations", uniqueConstraints = {
		@UniqueConstraint(name = "registrations_ticket_code_key", columnNames = "ticket_code")
})
public class Registration {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "event_id", nullable = false, foreignKey = @ForeignKey(name = "registrations_event_id_fkey"))
	private Event event;

	@Column(name = "full_name", nullable = false, length = 150)
	private String fullName;

	@Column(name = "email", nullable = false, length = 255)
	private String email;

	@Column(name = "mobile", nullable = false, length = 11)
	private String mobile;

	@Column(name = "ticket_code", nullable = false, length = 64)
	private String ticketCode;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 30)
	private RegistrationStatus status;

	@CreationTimestamp
	@Column(name = "registered_at", nullable = false, updatable = false)
	private Instant registeredAt;

	@Column(name = "checked_in_at", nullable = true)
	private Instant checkedInAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "checked_in_by", nullable = true,
			foreignKey = @ForeignKey(name = "registrations_checked_in_by_fkey"))
	private StaffUser checkedInBy;

	public Registration(Event event, String fullName, String email, String mobile, String ticketCode) {
		this(event, fullName, email, mobile, ticketCode, RegistrationStatus.CONFIRMED);
	}

	private Registration(
			Event event,
			String fullName,
			String email,
			String mobile,
			String ticketCode,
			RegistrationStatus status) {
		this.event = event;
		this.fullName = fullName;
		this.email = email;
		this.mobile = mobile;
		this.ticketCode = ticketCode;
		this.status = status;
	}

	public static Registration waitlisted(
			Event event,
			String fullName,
			String email,
			String mobile,
			String ticketCode) {
		return new Registration(event, fullName, email, mobile, ticketCode, RegistrationStatus.WAITLISTED);
	}

	protected Registration() {
	}

	public Long getId() {
		return id;
	}

	public Event getEvent() {
		return event;
	}

	public String getFullName() {
		return fullName;
	}

	public String getEmail() {
		return email;
	}

	public String getMobile() {
		return mobile;
	}

	public String getTicketCode() {
		return ticketCode;
	}

	public RegistrationStatus getStatus() {
		return status;
	}

	public Instant getRegisteredAt() {
		return registeredAt;
	}

	public Instant getCheckedInAt() {
		return checkedInAt;
	}

	public StaffUser getCheckedInBy() {
		return checkedInBy;
	}

	public void checkIn(Instant checkedInAt, StaffUser checkedInBy) {
		if (status != RegistrationStatus.CONFIRMED) {
			throw new IllegalStateException("Only confirmed registrations can be checked in.");
		}
		this.status = RegistrationStatus.CHECKED_IN;
		this.checkedInAt = checkedInAt;
		this.checkedInBy = checkedInBy;
	}

	public void cancel() {
		if (status != RegistrationStatus.CONFIRMED && status != RegistrationStatus.WAITLISTED) {
			throw new IllegalStateException("Only confirmed or waitlisted registrations can be cancelled.");
		}
		this.status = RegistrationStatus.CANCELLED;
		this.checkedInAt = null;
		this.checkedInBy = null;
	}

	public void promoteFromWaitlist() {
		if (status != RegistrationStatus.WAITLISTED) {
			throw new IllegalStateException("Only waitlisted registrations can be promoted.");
		}
		this.status = RegistrationStatus.CONFIRMED;
	}

	public void undoCheckIn() {
		if (status != RegistrationStatus.CHECKED_IN) {
			throw new IllegalStateException("Only checked-in registrations can be undone.");
		}
		this.status = RegistrationStatus.CONFIRMED;
		this.checkedInAt = null;
		this.checkedInBy = null;
	}

	public void updateContactIdentity(String fullName, String email) {
		this.fullName = fullName;
		this.email = email;
	}
}
