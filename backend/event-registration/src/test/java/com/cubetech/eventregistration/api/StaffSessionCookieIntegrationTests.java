package com.cubetech.eventregistration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StaffSessionCookieIntegrationTests {

	private final HttpClient httpClient = HttpClient.newHttpClient();

	@LocalServerPort
	private int port;

	@Autowired
	private ObjectMapper objectMapper;

	@Value("${app.seed.demo-staff-password}")
	private String demoStaffPassword;

	@Value("${server.servlet.session.cookie.name:JSESSIONID}")
	private String sessionCookieName;

	@Value("${server.servlet.session.cookie.http-only:true}")
	private boolean sessionCookieHttpOnly;

	@Value("${server.servlet.session.cookie.same-site:lax}")
	private String sessionCookieSameSite;

	@Test
	void loginSessionCookieUsesConfiguredHttpOnlyAndSameSiteSettings() throws Exception {
		HttpResponse<String> csrfResponse = httpClient.send(
				HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),
				HttpResponse.BodyHandlers.ofString());
		assertEquals(200, csrfResponse.statusCode());

		JsonNode csrfBody = objectMapper.readTree(csrfResponse.body());
		String csrfCookie = cookiePair(findCookie(csrfResponse, "XSRF-TOKEN"));
		HttpRequest loginRequest = HttpRequest.newBuilder(uri("/api/auth/login"))
				.header("Content-Type", "application/json")
				.header("Cookie", csrfCookie)
				.header(csrfBody.get("headerName").asString(), csrfBody.get("token").asString())
				.POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(Map.of(
						"username", "demo.staff",
						"password", demoStaffPassword))))
				.build();
		HttpResponse<String> loginResponse = httpClient.send(
				loginRequest,
				HttpResponse.BodyHandlers.ofString());
		assertEquals(200, loginResponse.statusCode());

		String sessionCookie = findCookie(loginResponse, sessionCookieName);
		assertEquals(
				sessionCookieHttpOnly,
				sessionCookie.toLowerCase(Locale.ROOT).contains("; httponly"));
		assertTrue(sessionCookie.toLowerCase(Locale.ROOT)
				.contains("; samesite=" + sessionCookieSameSite.toLowerCase(Locale.ROOT)));
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private static String findCookie(HttpResponse<?> response, String name) {
		List<String> cookies = response.headers().allValues("Set-Cookie");
		return cookies.stream()
				.filter(cookie -> cookie.startsWith(name + "="))
				.findFirst()
				.orElseThrow(() -> new AssertionError("Expected cookie " + name + " was not set."));
	}

	private static String cookiePair(String setCookieHeader) {
		return setCookieHeader.substring(0, setCookieHeader.indexOf(';'));
	}
}
