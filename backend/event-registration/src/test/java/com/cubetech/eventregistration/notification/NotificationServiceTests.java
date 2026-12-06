package com.cubetech.eventregistration.notification;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withUnauthorizedRequest;

import java.net.SocketTimeoutException;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

class NotificationServiceTests {

	@Test
	void returnsDisabledAndMakesNoRequestsWhenDisabled() {
		NotificationProperties props = new NotificationProperties();
		props.setEnabled(false);

		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		NotificationService service = new NotificationService(props, builder.build());

		NotificationService.DeliveryResult result =
				service.send(sampleEvent(1L, NotificationType.CONFIRMED, null));
		assertEquals(NotificationService.DeliveryResult.DISABLED, result);
		server.verify();
	}

	@Test
	void validatesRequiredPropertiesAndFrontendBaseUrl() {
		NotificationProperties disabled = new NotificationProperties();
		disabled.setEnabled(false);
		assertDoesNotThrow(disabled::validate);

		NotificationProperties invalidFrontendUrl = sandboxProps();
		invalidFrontendUrl.setFrontendBaseUrl("ftp://avante.example");
		assertThrows(IllegalStateException.class, invalidFrontendUrl::validate);

		NotificationProperties missingToken = sandboxProps();
		missingToken.setApiToken(" ");
		assertThrows(IllegalStateException.class, missingToken::validate);

		NotificationProperties missingSender = sandboxProps();
		missingSender.setSenderEmail("");
		assertThrows(IllegalStateException.class, missingSender::validate);

		NotificationProperties missingInboxInSandbox = sandboxProps();
		missingInboxInSandbox.setInboxId("");
		assertThrows(IllegalStateException.class, missingInboxInSandbox::validate);

		NotificationProperties liveWithoutInbox = liveProps();
		liveWithoutInbox.setInboxId("");
		liveWithoutInbox.setFrontendBaseUrl("https://avante.example/");
		assertDoesNotThrow(liveWithoutInbox::validate);
		assertEquals("https://send.api.mailtrap.io/api/send", liveWithoutInbox.resolveEndpointUrl());
		assertEquals("https://avante.example/tickets/lookup", liveWithoutInbox.resolveTicketLookupUrl());

		liveWithoutInbox.setFrontendBaseUrl("");
		assertNull(liveWithoutInbox.resolveTicketLookupUrl());
	}

	@Test
	void sendsBrandedHtmlAndPlainTextForAllFiveNotificationTypes() {
		NotificationProperties props = sandboxProps();
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

		server.expect(requestTo("https://sandbox.api.mailtrap.io/api/send/123456"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header("Authorization", "Bearer test-sandbox-token"))
				.andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
				.andExpect(jsonPath("$.from.email").value("no-reply@avante.test"))
				.andExpect(jsonPath("$.from.name").value("avante"))
				.andExpect(jsonPath("$.to[0].email").value("attendee@example.test"))
				.andExpect(jsonPath("$.subject").value("Registration confirmed: Cebu Dev Meetup"))
				.andExpect(jsonPath("$.text").value(allOf(
						containsString("avante — Events move forward."),
						containsString("You're registered!"),
						containsString("Retrieve Ticket: https://avante.example/tickets/lookup"),
						not(containsString("**")))))
				.andExpect(jsonPath("$.html").value(allOf(
						containsString("#172F52"),
						containsString("#22D3EE"),
						containsString("#F4F8FF"),
						containsString("#4A5D7E"),
						containsString("You&#39;re registered!"),
						containsString("https://avante.example/tickets/lookup"),
						containsString("Events move forward."))))
				.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

		server.expect(requestTo("https://sandbox.api.mailtrap.io/api/send/123456"))
				.andExpect(jsonPath("$.subject").value("Waitlist confirmation: Cebu Dev Meetup"))
				.andExpect(jsonPath("$.text").value(allOf(
						containsString("You're on the waitlist!"),
						containsString("Current waitlist position: #3"),
						containsString("confirmation is not guaranteed"),
						not(containsString("tickets/lookup")))))
				.andExpect(jsonPath("$.html").value(allOf(
						containsString("You&#39;re on the waitlist!"),
						containsString("Current waitlist position: #3"),
						not(containsString("tickets/lookup")))))
				.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

		server.expect(requestTo("https://sandbox.api.mailtrap.io/api/send/123456"))
				.andExpect(jsonPath("$.subject").value("Spot confirmed: Cebu Dev Meetup"))
				.andExpect(jsonPath("$.text").value(allOf(
						containsString("Your spot is confirmed!"),
						containsString("promoted from the waitlist"))))
				.andExpect(jsonPath("$.html").value(containsString("Your spot is confirmed!")))
				.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

		server.expect(requestTo("https://sandbox.api.mailtrap.io/api/send/123456"))
				.andExpect(jsonPath("$.subject").value("Registration cancelled: Cebu Dev Meetup"))
				.andExpect(jsonPath("$.text").value(allOf(
						containsString("Registration cancelled."),
						containsString("register again"),
						not(containsString("tickets/lookup")))))
				.andExpect(jsonPath("$.html").value(allOf(
						containsString("Registration cancelled."),
						not(containsString("tickets/lookup")))))
				.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

		server.expect(requestTo("https://sandbox.api.mailtrap.io/api/send/123456"))
				.andExpect(jsonPath("$.subject").value("Registration cancelled: Cebu Dev Meetup"))
				.andExpect(jsonPath("$.text").value(allOf(
						containsString("Your registration was cancelled."),
						containsString("cancelled by event staff"))))
				.andExpect(jsonPath("$.html").value(containsString("Your registration was cancelled.")))
				.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

		NotificationService service = new NotificationService(props, builder.build());
		assertEquals(NotificationService.DeliveryResult.SENT, service.send(sampleEvent(10L, NotificationType.CONFIRMED, null)));
		assertEquals(NotificationService.DeliveryResult.DUPLICATE, service.send(sampleEvent(10L, NotificationType.CONFIRMED, null)));
		assertEquals(NotificationService.DeliveryResult.SENT, service.send(sampleEvent(11L, NotificationType.WAITLISTED, 3)));
		assertEquals(NotificationService.DeliveryResult.SENT, service.send(sampleEvent(12L, NotificationType.PROMOTED, null)));
		assertEquals(NotificationService.DeliveryResult.SENT, service.send(sampleEvent(13L, NotificationType.ATTENDEE_CANCELLED, null)));
		assertEquals(NotificationService.DeliveryResult.SENT, service.send(sampleEvent(14L, NotificationType.STAFF_CANCELLED, null)));
		server.verify();
	}

	@Test
	void sendsLiveRequestEscapesHtmlAndOmitsLinkWhenBaseUrlBlank() {
		NotificationProperties props = liveProps();
		props.setFrontendBaseUrl("");

		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo("https://send.api.mailtrap.io/api/send"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header("Authorization", "Bearer test-live-token"))
				.andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
				.andExpect(jsonPath("$.subject").value("Registration confirmed: Dev & <Design>"))
				.andExpect(jsonPath("$.html").value(allOf(
						containsString("Dev &amp; &lt;Design&gt;"),
						not(containsString("<script>")),
						not(containsString("localhost")),
						not(containsString("tickets/lookup")))))
				.andExpect(jsonPath("$.text").value(not(containsString("localhost"))))
				.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

		NotificationService service = new NotificationService(props, builder.build());
		RegistrationNotificationEvent event = new RegistrationNotificationEvent(
				15L,
				NotificationType.CONFIRMED,
				"attendee@example.test",
				"<script>Andrea</script>",
				"Dev & <Design>",
				"Hall A & B",
				Instant.parse("2026-12-10T10:00:00Z"),
				null);

		assertEquals(NotificationService.DeliveryResult.SENT, service.send(event));
		server.verify();
	}

	@Test
	void returnsFailedOnHttp4xx5xxAndTimeouts() {
		NotificationProperties props = liveProps();
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

		server.expect(requestTo("https://send.api.mailtrap.io/api/send"))
				.andRespond(withUnauthorizedRequest());
		server.expect(requestTo("https://send.api.mailtrap.io/api/send"))
				.andRespond(withServerError());
		server.expect(requestTo("https://send.api.mailtrap.io/api/send"))
				.andRespond(request -> {
					throw new ResourceAccessException("Read timed out", new SocketTimeoutException("Read timed out"));
				});

		NotificationService service = new NotificationService(props, builder.build());

		assertEquals(
				NotificationService.DeliveryResult.FAILED,
				service.send(sampleEvent(20L, NotificationType.CONFIRMED, null)));
		assertEquals(
				NotificationService.DeliveryResult.FAILED,
				service.send(sampleEvent(21L, NotificationType.PROMOTED, null)));
		assertEquals(
				NotificationService.DeliveryResult.FAILED,
				service.send(sampleEvent(22L, NotificationType.ATTENDEE_CANCELLED, null)));
		server.verify();
	}

	@Test
	void retriesOnMailtrap429RateLimitAndSucceeds() {
		NotificationProperties props = sandboxProps();
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		NotificationService service = new NotificationService(props, builder.build());

		server.expect(requestTo("https://sandbox.api.mailtrap.io/api/send/123456"))
				.andRespond(org.springframework.test.web.client.response.MockRestResponseCreators
						.withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS));
		server.expect(requestTo("https://sandbox.api.mailtrap.io/api/send/123456"))
				.andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

		assertEquals(
				NotificationService.DeliveryResult.SENT,
				service.send(sampleEvent(23L, NotificationType.PROMOTED, null)));
		server.verify();
	}

	private static NotificationProperties sandboxProps() {
		NotificationProperties props = new NotificationProperties();
		props.setEnabled(true);
		props.setApiToken("test-sandbox-token");
		props.setSenderEmail("no-reply@avante.test");
		props.setSenderName("avante");
		props.setSandbox(true);
		props.setInboxId("123456");
		props.setFrontendBaseUrl("https://avante.example/");
		props.setRateLimitRetryDelayMs(0L);
		return props;
	}

	private static NotificationProperties liveProps() {
		NotificationProperties props = new NotificationProperties();
		props.setEnabled(true);
		props.setApiToken("test-live-token");
		props.setSenderEmail("no-reply@avante.test");
		props.setSenderName("avante");
		props.setSandbox(false);
		props.setFrontendBaseUrl("https://avante.example");
		return props;
	}

	private static RegistrationNotificationEvent sampleEvent(
			Long registrationId,
			NotificationType type,
			Integer position) {
		return new RegistrationNotificationEvent(
				registrationId,
				type,
				"attendee@example.test",
				"Andrea Santos",
				"Cebu Dev Meetup",
				"Ayala Center Cebu",
				Instant.parse("2026-12-10T10:00:00Z"),
				position);
	}
}
