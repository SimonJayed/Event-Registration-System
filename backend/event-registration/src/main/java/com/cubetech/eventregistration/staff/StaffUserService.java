package com.cubetech.eventregistration.staff;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import com.cubetech.eventregistration.audit.AuditAction;
import com.cubetech.eventregistration.audit.AuditLogService;
import com.cubetech.eventregistration.audit.AuditTargetType;
import com.cubetech.eventregistration.common.error.ApiException;
import com.cubetech.eventregistration.staff.dto.CreateStaffUserRequest;
import com.cubetech.eventregistration.staff.dto.ResetStaffPasswordResponse;
import com.cubetech.eventregistration.staff.dto.StaffProfileResponse;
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
	private static final String TEMP_PASSWORD_UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
	private static final String TEMP_PASSWORD_LOWER = "abcdefghijkmnopqrstuvwxyz";
	private static final String TEMP_PASSWORD_DIGITS = "23456789";
	private static final String TEMP_PASSWORD_SYMBOLS = "!@#$%&*-_";
	private static final String TEMP_PASSWORD_ALL =
			TEMP_PASSWORD_UPPER + TEMP_PASSWORD_LOWER + TEMP_PASSWORD_DIGITS + TEMP_PASSWORD_SYMBOLS;
	private static final int TEMP_PASSWORD_LENGTH = 16;
	private static final SecureRandom SECURE_RANDOM = new SecureRandom();

	private final StaffUserRepository staffUserRepository;
	private final PasswordEncoder passwordEncoder;
	private final AuditLogService auditLogService;

	public StaffUserService(
			StaffUserRepository staffUserRepository,
			PasswordEncoder passwordEncoder,
			AuditLogService auditLogService) {
		this.staffUserRepository = staffUserRepository;
		this.passwordEncoder = passwordEncoder;
		this.auditLogService = auditLogService;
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
	public ResetStaffPasswordResponse resetPassword(Long userId, String currentUsername) {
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
		String temporaryPassword = generateTemporaryPassword();
		target.issueTemporaryPassword(passwordEncoder.encode(temporaryPassword), Instant.now());
		StaffUser saved = staffUserRepository.save(target);
		auditLogService.record(
				AuditAction.STAFF_PASSWORD_RESET,
				AuditTargetType.STAFF_USER,
				saved.getId(),
				"Reset password for staff account " + saved.getUsername() + " (#" + saved.getId() + ")");
		return new ResetStaffPasswordResponse(
				saved.getId(),
				saved.getUsername(),
				saved.getName(),
				temporaryPassword);
	}

	@Transactional
	public StaffProfileResponse changeOwnPassword(String username, String currentPassword, String newPassword) {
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
		user.completePasswordChange(passwordEncoder.encode(newPassword), Instant.now());
		return StaffProfileResponse.from(staffUserRepository.save(user));
	}

	private static String generateTemporaryPassword() {
		char[] chars = new char[TEMP_PASSWORD_LENGTH];
		chars[0] = randomChar(TEMP_PASSWORD_UPPER);
		chars[1] = randomChar(TEMP_PASSWORD_LOWER);
		chars[2] = randomChar(TEMP_PASSWORD_DIGITS);
		chars[3] = randomChar(TEMP_PASSWORD_SYMBOLS);
		for (int i = 4; i < TEMP_PASSWORD_LENGTH; i++) {
			chars[i] = randomChar(TEMP_PASSWORD_ALL);
		}
		for (int i = chars.length - 1; i > 0; i--) {
			int j = SECURE_RANDOM.nextInt(i + 1);
			char swap = chars[i];
			chars[i] = chars[j];
			chars[j] = swap;
		}
		return new String(chars);
	}

	private static char randomChar(String alphabet) {
		return alphabet.charAt(SECURE_RANDOM.nextInt(alphabet.length()));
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
