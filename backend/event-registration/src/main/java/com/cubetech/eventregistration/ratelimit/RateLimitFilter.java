package com.cubetech.eventregistration.ratelimit;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Pattern;

import com.cubetech.eventregistration.common.error.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

public class RateLimitFilter extends OncePerRequestFilter {

	private static final Pattern CHECK_IN_PATH = Pattern.compile("^/api/staff/events/\\d+/check-ins$");

	private final RateLimitProperties properties;
	private final InMemoryRateLimiter rateLimiter;
	private final ObjectMapper objectMapper;

	public RateLimitFilter(
			RateLimitProperties properties,
			InMemoryRateLimiter rateLimiter,
			ObjectMapper objectMapper) {
		this.properties = properties;
		this.rateLimiter = rateLimiter;
		this.objectMapper = objectMapper;
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		if (!properties.isEnabled()) {
			filterChain.doFilter(request, response);
			return;
		}

		EndpointLimit limit = resolveLimit(request);
		if (limit == null) {
			filterChain.doFilter(request, response);
			return;
		}

		int windowSeconds = Math.max(1, properties.getWindowSeconds());
		String clientIp = resolveClientIp(request);
		boolean allowed = rateLimiter.tryAcquire(
				limit.bucketName(),
				clientIp,
				limit.maxRequests(),
				Duration.ofSeconds(windowSeconds));
		if (!allowed) {
			response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
			response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(windowSeconds));
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			objectMapper.writeValue(
					response.getWriter(),
					new ApiErrorResponse(
							HttpStatus.TOO_MANY_REQUESTS.value(),
							"TOO_MANY_REQUESTS",
							"Too many requests. Please try again later.",
							Map.of()));
			return;
		}

		filterChain.doFilter(request, response);
	}

	private EndpointLimit resolveLimit(HttpServletRequest request) {
		String method = request.getMethod();
		String path = request.getRequestURI();
		if (HttpMethod.POST.matches(method)) {
			if ("/api/auth/login".equals(path)) {
				return new EndpointLimit("AUTH_LOGIN", properties.getLoginMaxRequests());
			}
			if ("/api/tickets/lookup".equals(path)) {
				return new EndpointLimit("TICKET_LOOKUP", properties.getTicketLookupMaxRequests());
			}
			if ("/api/tickets/cancel".equals(path)) {
				return new EndpointLimit("TICKET_CANCEL", properties.getTicketCancelMaxRequests());
			}
			if (CHECK_IN_PATH.matcher(path).matches()) {
				return new EndpointLimit("STAFF_CHECK_IN", properties.getCheckInMaxRequests());
			}
		} else if (HttpMethod.GET.matches(method) && "/api/tickets/lookup".equals(path)) {
			return new EndpointLimit("TICKET_LOOKUP", properties.getTicketLookupMaxRequests());
		}
		return null;
	}

	private String resolveClientIp(HttpServletRequest request) {
		if (properties.isTrustForwardedFor()) {
			String forwarded = request.getHeader("X-Forwarded-For");
			if (forwarded != null && !forwarded.isBlank()) {
				String firstHop = forwarded.split(",")[0].trim();
				if (!firstHop.isEmpty()) {
					return firstHop;
				}
			}
		}
		String remoteAddr = request.getRemoteAddr();
		return remoteAddr == null || remoteAddr.isBlank() ? "unknown" : remoteAddr;
	}

	private record EndpointLimit(String bucketName, int maxRequests) {
	}
}
