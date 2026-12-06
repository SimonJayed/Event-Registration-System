package com.cubetech.eventregistration.staff;

import java.time.Instant;
import java.util.Map;

import com.cubetech.eventregistration.common.error.ApiErrorResponse;
import com.cubetech.eventregistration.config.StaffCsrfTokenRequestHandler;
import com.cubetech.eventregistration.config.StaffSessionGuardFilter;
import com.cubetech.eventregistration.staff.dto.ChangePasswordRequest;
import com.cubetech.eventregistration.staff.dto.CsrfTokenResponse;
import com.cubetech.eventregistration.staff.dto.StaffLoginRequest;
import com.cubetech.eventregistration.staff.dto.StaffProfileResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StaffAuthController {

	private final AuthenticationManager authenticationManager;
	private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
	private final SecurityContextRepository securityContextRepository;
	private final LogoutHandler logoutHandler;
	private final StaffUserRepository staffUserRepository;
	private final StaffUserService staffUserService;

	public StaffAuthController(
			AuthenticationManager authenticationManager,
			SessionAuthenticationStrategy sessionAuthenticationStrategy,
			SecurityContextRepository securityContextRepository,
			LogoutHandler logoutHandler,
			StaffUserRepository staffUserRepository,
			StaffUserService staffUserService) {
		this.authenticationManager = authenticationManager;
		this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
		this.securityContextRepository = securityContextRepository;
		this.logoutHandler = logoutHandler;
		this.staffUserRepository = staffUserRepository;
		this.staffUserService = staffUserService;
	}

	@GetMapping("/api/auth/csrf")
	public CsrfTokenResponse csrf(HttpServletRequest request) {
		CsrfToken csrfToken = StaffCsrfTokenRequestHandler.rawToken(request);
		return new CsrfTokenResponse(csrfToken.getHeaderName(), csrfToken.getToken());
	}

	@PostMapping("/api/auth/login")
	public ResponseEntity<?> login(
			@Valid @RequestBody StaffLoginRequest request,
			HttpServletRequest httpRequest,
			HttpServletResponse httpResponse) {
		Authentication authentication;
		try {
			authentication = authenticationManager.authenticate(
					UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()));
		} catch (AuthenticationException exception) {
			SecurityContextHolder.clearContext();
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
					.body(new ApiErrorResponse(
							HttpStatus.UNAUTHORIZED.value(),
							"UNAUTHORIZED",
							"Invalid username or password.",
							Map.of()));
		}

		sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);
		SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
		securityContext.setAuthentication(authentication);
		SecurityContextHolder.setContext(securityContext);
		securityContextRepository.saveContext(securityContext, httpRequest, httpResponse);
		httpRequest.getSession(true).setAttribute(
				StaffSessionGuardFilter.SESSION_ISSUED_AT_ATTR,
				Instant.now());

		StaffUser staffUser = staffUserRepository.findByUsername(authentication.getName())
				.orElseThrow(() -> new IllegalStateException("Authenticated staff account is unavailable."));
		return ResponseEntity.ok(StaffProfileResponse.from(staffUser));
	}

	@GetMapping("/api/auth/me")
	public StaffProfileResponse currentStaff(Authentication authentication) {
		StaffUser staffUser = staffUserRepository.findByUsername(authentication.getName())
				.orElseThrow(() -> new IllegalStateException("Authenticated staff account is unavailable."));
		return StaffProfileResponse.from(staffUser);
	}

	@PostMapping("/api/auth/change-password")
	public StaffProfileResponse changePassword(
			@Valid @RequestBody ChangePasswordRequest request,
			HttpServletRequest httpRequest,
			Authentication authentication) {
		StaffProfileResponse updated = staffUserService.changeOwnPassword(
				authentication.getName(),
				request.currentPassword(),
				request.newPassword());
		var session = httpRequest.getSession(false);
		if (session != null) {
			session.setAttribute(StaffSessionGuardFilter.SESSION_ISSUED_AT_ATTR, Instant.now());
		}
		return updated;
	}

	@PostMapping("/api/auth/logout")
	public ResponseEntity<Void> logout(
			HttpServletRequest request,
			HttpServletResponse response,
			Authentication authentication) {
		logoutHandler.logout(request, response, authentication);
		return ResponseEntity.noContent().build();
	}
}
