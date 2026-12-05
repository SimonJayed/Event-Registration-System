package com.cubetech.eventregistration.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prod")
@TestPropertySource(properties = {
		"app.cors.allowed-origins=https://app.example.com"
})
class Level3CorsAndProdConfigTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private Environment environment;

	@Test
	void allowsConfiguredCredentialedOriginRejectsOtherOriginsAndPreservesCsrf() throws Exception {
		mockMvc.perform(get("/api/events")
						.header(HttpHeaders.ORIGIN, "https://app.example.com"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://app.example.com"))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

		mockMvc.perform(options("/api/auth/login")
						.header(HttpHeaders.ORIGIN, "https://app.example.com")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
						.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Content-Type,X-XSRF-TOKEN"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://app.example.com"))
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

		mockMvc.perform(get("/api/events")
						.header(HttpHeaders.ORIGIN, "https://evil.example.com"))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

		// Even from an allowed origin, unsafe requests still require a valid CSRF token
		mockMvc.perform(post("/api/auth/login")
						.header(HttpHeaders.ORIGIN, "https://app.example.com")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"staff\",\"password\":\"wrong\"}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void rejectsWildcardOriginWhenCredentialsAreEnabled() {
		PublicApiSecurityConfiguration config = new PublicApiSecurityConfiguration();
		assertThrows(IllegalStateException.class, () -> config.corsConfigurationSource(List.of("*")));
	}

	@Test
	void prodProfileEnforcesSecureHttpOnlyCookiesAndForwardHeadersStrategy() {
		assertEquals("true", environment.getProperty("server.servlet.session.cookie.secure"));
		assertEquals("true", environment.getProperty("server.servlet.session.cookie.http-only"));
		assertEquals("lax", environment.getProperty("server.servlet.session.cookie.same-site"));
		assertEquals("framework", environment.getProperty("server.forward-headers-strategy"));
	}
}
