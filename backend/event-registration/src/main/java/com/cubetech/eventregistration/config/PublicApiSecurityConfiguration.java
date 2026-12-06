package com.cubetech.eventregistration.config;

import org.springframework.context.annotation.Bean;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import com.cubetech.eventregistration.common.error.ApiErrorResponse;
import com.cubetech.eventregistration.ratelimit.InMemoryRateLimiter;
import com.cubetech.eventregistration.ratelimit.RateLimitFilter;
import com.cubetech.eventregistration.ratelimit.RateLimitProperties;
import com.cubetech.eventregistration.staff.StaffUserRepository;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.authentication.logout.CompositeLogoutHandler;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfLogoutHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties(RateLimitProperties.class)
public class PublicApiSecurityConfiguration {

	@Bean
	InMemoryRateLimiter inMemoryRateLimiter() {
		return new InMemoryRateLimiter();
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(
			@Value("${app.cors.allowed-origins:}") List<String> allowedOrigins) {
		List<String> cleanOrigins = allowedOrigins.stream()
				.map(String::trim)
				.filter(origin -> !origin.isEmpty())
				.toList();
		if (cleanOrigins.stream().anyMatch("*"::equals)) {
			throw new IllegalStateException(
					"Wildcard '*' is not allowed in app.cors.allowed-origins when credentials are enabled.");
		}
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(cleanOrigins);
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		configuration.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN", "X-Requested-With"));
		configuration.setAllowCredentials(true);
		configuration.setMaxAge(3600L);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", configuration);
		return source;
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration)
			throws Exception {
		return authenticationConfiguration.getAuthenticationManager();
	}

	@Bean
	CookieCsrfTokenRepository csrfTokenRepository(
			@Value("${server.servlet.session.cookie.secure:false}") boolean secureCookies) {
		CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		repository.setCookieName("XSRF-TOKEN");
		repository.setHeaderName("X-XSRF-TOKEN");
		repository.setCookiePath("/");
		repository.setCookieCustomizer(cookie -> cookie
				.httpOnly(false)
				.sameSite("Lax")
				.secure(secureCookies));
		return repository;
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		HttpSessionSecurityContextRepository repository = new HttpSessionSecurityContextRepository();
		repository.setDisableUrlRewriting(true);
		return repository;
	}

	@Bean
	SessionAuthenticationStrategy sessionAuthenticationStrategy(CookieCsrfTokenRepository csrfTokenRepository) {
		return new CompositeSessionAuthenticationStrategy(List.of(
				new ChangeSessionIdAuthenticationStrategy(),
				new CsrfAuthenticationStrategy(csrfTokenRepository)));
	}

	@Bean
	LogoutHandler logoutHandler(
			CookieCsrfTokenRepository csrfTokenRepository,
			SecurityContextRepository securityContextRepository) {
		SecurityContextLogoutHandler securityContextLogoutHandler = new SecurityContextLogoutHandler();
		securityContextLogoutHandler.setSecurityContextRepository(securityContextRepository);
		return new CompositeLogoutHandler(
				new CsrfLogoutHandler(csrfTokenRepository),
				securityContextLogoutHandler);
	}

	@Bean
	SecurityFilterChain publicApiSecurityFilterChain(
			HttpSecurity http,
			CookieCsrfTokenRepository csrfTokenRepository,
			SecurityContextRepository securityContextRepository,
			CorsConfigurationSource corsConfigurationSource,
			RateLimitProperties rateLimitProperties,
			InMemoryRateLimiter inMemoryRateLimiter,
			StaffUserRepository staffUserRepository,
			ObjectMapper objectMapper) throws Exception {
		RateLimitFilter rateLimitFilter = new RateLimitFilter(rateLimitProperties, inMemoryRateLimiter, objectMapper);
		StaffSessionGuardFilter staffSessionGuardFilter =
				new StaffSessionGuardFilter(staffUserRepository, objectMapper);
		return http
				.cors(cors -> cors.configurationSource(corsConfigurationSource))
				.addFilterAfter(rateLimitFilter, CsrfFilter.class)
				.addFilterAfter(staffSessionGuardFilter, AuthorizationFilter.class)
				.csrf(csrf -> csrf
						.csrfTokenRepository(csrfTokenRepository)
						.csrfTokenRequestHandler(new StaffCsrfTokenRequestHandler()))
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
						.sessionFixation(fixation -> fixation.changeSessionId()))
				.securityContext(securityContext -> securityContext
						.securityContextRepository(securityContextRepository))
				.requestCache(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.exceptionHandling(exceptionHandling -> exceptionHandling
						.authenticationEntryPoint((request, response, exception) -> writeError(
								objectMapper,
								response,
								HttpStatus.UNAUTHORIZED,
								"UNAUTHORIZED",
								"Authentication is required."))
						.accessDeniedHandler((request, response, exception) -> writeError(
								objectMapper,
								response,
								HttpStatus.FORBIDDEN,
								"FORBIDDEN",
								"Access is denied.")))
				.authorizeHttpRequests(authorize -> authorize
						.requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/events", "/api/auth/csrf")
						.permitAll()
						.requestMatchers(PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/events/{eventId}"))
						.permitAll()
						.requestMatchers(HttpMethod.POST,
								"/api/events/*/registrations",
								"/api/events/*/waitlist",
								"/api/tickets/lookup",
								"/api/tickets/cancel",
								"/api/auth/login")
						.permitAll()
						.requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
						.requestMatchers(HttpMethod.POST, "/api/auth/logout", "/api/auth/change-password").authenticated()
						.requestMatchers(HttpMethod.GET, "/api/staff/events")
						.hasAnyRole("ORGANIZER", "DOOR_STAFF")
						.requestMatchers(PathPatternRequestMatcher.pathPattern(
								HttpMethod.GET, "/api/staff/events/{eventId}/registrations"))
						.hasAnyRole("ORGANIZER", "DOOR_STAFF")
						.requestMatchers(PathPatternRequestMatcher.pathPattern(
								HttpMethod.POST, "/api/staff/events/{eventId}/check-ins"))
						.hasAnyRole("ORGANIZER", "DOOR_STAFF")
						.requestMatchers("/api/staff/**").hasRole("ORGANIZER")
						.anyRequest().denyAll())
				.build();
	}

	private static void writeError(
			ObjectMapper objectMapper,
			HttpServletResponse response,
			HttpStatus status,
			String code,
			String message) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		objectMapper.writeValue(response.getOutputStream(),
				new ApiErrorResponse(status.value(), code, message, Map.of()));
	}

}
