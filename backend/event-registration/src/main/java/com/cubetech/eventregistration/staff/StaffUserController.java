package com.cubetech.eventregistration.staff;

import java.util.List;

import com.cubetech.eventregistration.staff.dto.CreateStaffUserRequest;
import com.cubetech.eventregistration.staff.dto.ResetStaffPasswordRequest;
import com.cubetech.eventregistration.staff.dto.StaffUserResponse;
import com.cubetech.eventregistration.staff.dto.UpdateStaffUserRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff/users")
public class StaffUserController {

	private final StaffUserService staffUserService;

	public StaffUserController(StaffUserService staffUserService) {
		this.staffUserService = staffUserService;
	}

	@GetMapping
	public List<StaffUserResponse> listUsers() {
		return staffUserService.listUsers();
	}

	@PostMapping
	public ResponseEntity<StaffUserResponse> createUser(
			@Valid @RequestBody CreateStaffUserRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(staffUserService.createUser(request));
	}

	@PatchMapping("/{userId}")
	public StaffUserResponse updateUser(
			@PathVariable Long userId,
			@Valid @RequestBody UpdateStaffUserRequest request,
			Authentication authentication) {
		return staffUserService.updateUser(userId, request, authentication.getName());
	}

	@PostMapping("/{userId}/reset-password")
	public ResponseEntity<Void> resetPassword(
			@PathVariable Long userId,
			@Valid @RequestBody ResetStaffPasswordRequest request,
			Authentication authentication) {
		staffUserService.resetPassword(userId, request.newPassword(), authentication.getName());
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/{userId}")
	public ResponseEntity<Void> deleteUser(
			@PathVariable Long userId,
			Authentication authentication) {
		staffUserService.deleteUser(userId, authentication.getName());
		return ResponseEntity.noContent().build();
	}
}
