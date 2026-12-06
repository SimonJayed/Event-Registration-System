package com.cubetech.eventregistration.staff;

import java.util.List;
import java.util.Set;

import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.staff.dto.CreateStaffUserRequest;
import com.cubetech.eventregistration.staff.dto.StaffUserResponse;
import com.cubetech.eventregistration.staff.dto.UpdateStaffUserRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffUserService {

	private static final Set<String> ALLOWED_ROLES = Set.of("ORGANIZER", "DOOR_STAFF");

	private final StaffUserRepository staffUserRepository;
	private final PasswordEncoder passwordEncoder;

	public StaffUserService(
			StaffUserRepository staffUserRepository,
			PasswordEncoder passwordEncoder) {
		this.staffUserRepository = staffUserRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional(readOnly = true)
	public List<StaffUserResponse> listUsers() {
		return staffUserRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
				.stream()
				.map(StaffUserResponse::from)
				.toList();
	}

	@Transactional
	public StaffUserResponse createUser(CreateStaffUserRequest request) {
		String role = normalizeRole(request.role());
		String username = request.username().trim();
		if (staffUserRepository.findByUsername(username).isPresent()) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"USERNAME_TAKEN",
					"A staff account with that username already exists.");
		}
		StaffUser created = staffUserRepository.save(new StaffUser(
				request.name().trim(),
				username,
				passwordEncoder.encode(request.password()),
				role));
		return StaffUserResponse.from(created);
	}

	@Transactional
	public StaffUserResponse updateUser(
			Long userId,
			UpdateStaffUserRequest request,
			String currentUsername) {
		StaffUser target = staffUserRepository.findById(userId)
				.orElseThrow(() -> new ApiException(
						HttpStatus.NOT_FOUND,
						"STAFF_NOT_FOUND",
						"Staff member could not be found."));
		String role = normalizeRole(request.role());
		if (target.getUsername().equals(currentUsername) && !"ORGANIZER".equals(role)) {
			throw new ApiException(
					HttpStatus.BAD_REQUEST,
					"CANNOT_DEMOTE_SELF",
					"You cannot remove your own organizer role while signed in.");
		}
		target.updateDetails(request.name().trim(), role);
		return StaffUserResponse.from(staffUserRepository.save(target));
	}

	@Transactional
	public void resetPassword(Long userId, String newPassword, String currentUsername) {
		StaffUser target = staffUserRepository.findById(userId)
				.orElseThrow(() -> new ApiException(
						HttpStatus.NOT_FOUND,
						"STAFF_NOT_FOUND",
						"Staff member could not be found."));
		if (target.getUsername().equals(currentUsername)) {
			throw new ApiException(
					HttpStatus.BAD_REQUEST,
					"USE_CHANGE_PASSWORD",
					"Use Change Password to update your own password.");
		}
		target.updatePasswordHash(passwordEncoder.encode(newPassword));
		staffUserRepository.save(target);
	}

	@Transactional
	public void changeOwnPassword(String username, String currentPassword, String newPassword) {
		StaffUser user = staffUserRepository.findByUsername(username)
				.orElseThrow(() -> new ApiException(
						HttpStatus.NOT_FOUND,
						"STAFF_NOT_FOUND",
						"Staff account could not be found."));
		if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
			throw new ApiException(
					HttpStatus.BAD_REQUEST,
					"INVALID_CURRENT_PASSWORD",
					"Current password is incorrect.");
		}
		user.updatePasswordHash(passwordEncoder.encode(newPassword));
		staffUserRepository.save(user);
	}

	@Transactional
	public void deleteUser(Long userId, String currentUsername) {
		StaffUser target = staffUserRepository.findById(userId)
				.orElseThrow(() -> new ApiException(
						HttpStatus.NOT_FOUND,
						"STAFF_NOT_FOUND",
						"Staff member could not be found."));
		if (target.getUsername().equals(currentUsername)) {
			throw new ApiException(
					HttpStatus.BAD_REQUEST,
					"CANNOT_DELETE_SELF",
					"You cannot remove your own account while signed in.");
		}
		try {
			staffUserRepository.delete(target);
			staffUserRepository.flush();
		} catch (DataIntegrityViolationException ex) {
			throw new ApiException(
					HttpStatus.CONFLICT,
					"STAFF_HAS_AUDIT_HISTORY",
					"Staff members with audit log history cannot be removed.");
		}
	}

	private String normalizeRole(String rawRole) {
		String role = rawRole == null ? "" : rawRole.trim().toUpperCase();
		if (!ALLOWED_ROLES.contains(role)) {
			throw new ApiException(
					HttpStatus.BAD_REQUEST,
					"INVALID_STAFF_ROLE",
					"Role must be ORGANIZER or DOOR_STAFF.");
		}
		return role;
	}
}
