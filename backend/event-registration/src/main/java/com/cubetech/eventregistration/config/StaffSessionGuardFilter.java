package com.cubetech.eventregistration.config;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import com.cubetech.eventregistration.common.error.ApiErrorResponse;
import com.cubetech.eventregistration.staff.StaffUser;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

public class StaffSessionGuardFilter extends OncePerRequestFilter {

	public static final String SESSION_ISSUED_AT_ATTR = "STAFF_SESSION_ISSUED_AT";

	private final StaffUserRepository staffUserRepository;
	private final ObjectMapper objectMapper;

	public StaffSessionGuardFilter(StaffUserRepository staffUserRepository, ObjectMapper objectMapper) {
		this.staffUserRepository = staffUserRepository;
		this.objectMapper = objectMapper;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI();
		return !path.startsWith("/api/")
				|| "/api/auth/login".equals(path)
				|| "/api/auth/csrf".equals(path)
				|| "/api/auth/logout".equals(path);
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null
				|| !authentication.isAuthenticated()
				|| authentication instanceof AnonymousAuthenticationToken) {
			filterChain.doFilter(request, response);
			return;
		}

		Optional<StaffUser> staffOpt = staffUserRepository.findByUsername(authentication.getName());
		if (staffOpt.isEmpty()) {
			filterChain.doFilter(request, response);
			return;
		}

		StaffUser staffUser = staffOpt.get();
		HttpSession session = request.getSession(false);
		if (session != null
				&& session.getAttribute(SESSION_ISSUED_AT_ATTR) instanceof Instant issuedAt
				&& staffUser.getPasswordUpdatedAt() != null
				&& staffUser.getPasswordUpdatedAt().isAfter(issuedAt)) {
			session.invalidate();
			SecurityContextHolder.clearContext();
			writeError(
					response,
					HttpStatus.UNAUTHORIZED,
					"SESSION_EXPIRED",
					"Your session has expired. Please sign in again.");
			return;
		}

		if (staffUser.isPasswordChangeRequired() && request.getRequestURI().startsWith("/api/staff/")) {
			writeError(
					response,
					HttpStatus.FORBIDDEN,
					"PASSWORD_CHANGE_REQUIRED",
					"You must change your temporary password before continuing.");
			return;
		}

		filterChain.doFilter(request, response);
	}

	private void writeError(
			HttpServletResponse response,
			HttpStatus status,
			String code,
			String message) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		objectMapper.writeValue(
				response.getOutputStream(),
				new ApiErrorResponse(status.value(), code, message, Map.of()));
	}
}
