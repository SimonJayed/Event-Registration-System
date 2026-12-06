package com.cubetech.eventregistration.staff;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "staff_users", uniqueConstraints = {
		@UniqueConstraint(name = "staff_users_username_key", columnNames = "username")
})
public class StaffUser {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "name", nullable = false, length = 150)
	private String name;

	@Column(name = "username", nullable = false, length = 100)
	private String username;

	@Column(name = "password_hash", nullable = false, length = 255)
	private String passwordHash;

	@Column(name = "role", nullable = false, length = 30)
	private String role;

	@Column(name = "password_change_required", nullable = false)
	private boolean passwordChangeRequired;

	@Column(name = "password_updated_at")
	private Instant passwordUpdatedAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	public StaffUser(String name, String username, String passwordHash, String role) {
		this.name = name;
		this.username = username;
		this.passwordHash = passwordHash;
		this.role = role;
	}

	protected StaffUser() {
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getUsername() {
		return username;
	}

	public String getRole() {
		return role;
	}

	public boolean isPasswordChangeRequired() {
		return passwordChangeRequired;
	}

	public Instant getPasswordUpdatedAt() {
		return passwordUpdatedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	String getPasswordHash() {
		return passwordHash;
	}

	public void updateDetails(String name, String role) {
		this.name = name;
		this.role = role;
	}

	public void updatePasswordHash(String passwordHash) {
		this.passwordHash = passwordHash;
	}

	public void issueTemporaryPassword(String passwordHash, Instant updatedAt) {
		this.passwordHash = passwordHash;
		this.passwordChangeRequired = true;
		this.passwordUpdatedAt = updatedAt;
	}

	public void completePasswordChange(String passwordHash, Instant updatedAt) {
		this.passwordHash = passwordHash;
		this.passwordChangeRequired = false;
		this.passwordUpdatedAt = updatedAt;
	}
}
