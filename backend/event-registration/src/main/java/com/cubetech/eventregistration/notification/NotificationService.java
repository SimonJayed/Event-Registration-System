package com.cubetech.eventregistration.notification;

import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.HtmlUtils;

@Service
@EnableConfigurationProperties(NotificationProperties.class)
public class NotificationService {

	private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
	private static final ZoneId EVENT_ZONE = ZoneId.of("Asia/Manila");
	private static final DateTimeFormatter EVENT_TIME_FORMAT =
			DateTimeFormatter.ofPattern("MMM d, yyyy 'at' h:mm a 'PHT'", Locale.ENGLISH);
	private static final int MAX_DEDUP_KEYS = 10_000;
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

	private static final String COLOR_NAVY = "#172F52";
	private static final String COLOR_CYAN = "#22D3EE";
	private static final String COLOR_ICE = "#F4F8FF";
	private static final String COLOR_TEXT_MUTED = "#4A5D7E";
	private static final String COLOR_BORDER = "#DCE6F5";

	public enum DeliveryResult {
		SENT,
		DISABLED,
		DUPLICATE,
		FAILED
	}

	private final NotificationProperties properties;
	private final RestClient restClient;
	private final Set<NotificationKey> sentNotifications = ConcurrentHashMap.newKeySet();

	@Autowired
	public NotificationService(
			NotificationProperties properties,
			ObjectProvider<RestClient.Builder> restClientBuilderProvider) {
		this(properties, resolveRestClient(restClientBuilderProvider.getIfAvailable()));
	}

	NotificationService(NotificationProperties properties, RestClient restClient) {
		this.properties = properties;
		this.restClient = restClient;
	}

	private static RestClient resolveRestClient(RestClient.Builder customBuilder) {
		if (customBuilder != null) {
			return customBuilder.build();
		}
		SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
		requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
		requestFactory.setReadTimeout(READ_TIMEOUT);
		return RestClient.builder().requestFactory(requestFactory).build();
	}

	public DeliveryResult send(RegistrationNotificationEvent event) {
		if (!properties.isEnabled()) {
			log.debug("Email delivery skipped (Mailtrap disabled) for notification type={} registrationId={}",
					event.type(),
					event.registrationId());
			return DeliveryResult.DISABLED;
		}

		if (sentNotifications.size() > MAX_DEDUP_KEYS) {
			sentNotifications.clear();
		}
		NotificationKey key = new NotificationKey(event.registrationId(), event.type());
		if (!sentNotifications.add(key)) {
			return DeliveryResult.DUPLICATE;
		}

		String ticketLookupUrl = properties.resolveTicketLookupUrl();
		EmailContent content = buildEmailContent(event, ticketLookupUrl);

		MailtrapSendRequest payload = new MailtrapSendRequest(
				new MailtrapAddress(properties.getSenderEmail().strip(), properties.getSenderName().strip()),
				List.of(new MailtrapRecipient(event.recipientEmail())),
				buildSubject(event),
				renderTextEmail(event, content),
				renderHtmlEmail(event, content));

		int maxAttempts = 4;
		for (int attempt = 1; attempt <= maxAttempts; attempt++) {
			try {
				restClient.post()
						.uri(properties.resolveEndpointUrl())
						.header("Authorization", "Bearer " + properties.getApiToken().strip())
						.contentType(MediaType.APPLICATION_JSON)
						.body(payload)
						.retrieve()
						.toBodilessEntity();
				return DeliveryResult.SENT;
			} catch (RestClientResponseException exception) {
				int statusCode = exception.getStatusCode().value();
				if (statusCode == 429 && attempt < maxAttempts) {
					long delayMs = resolveRetryDelayMs(exception, attempt, properties.getRateLimitRetryDelayMs());
					log.warn("Mailtrap rate-limited notification type={} registrationId={} (attempt {}/{}); retrying in {}ms",
							event.type(),
							event.registrationId(),
							attempt,
							maxAttempts,
							delayMs);
					sleepBeforeRetry(delayMs);
					continue;
				}
				sentNotifications.remove(key);
				log.warn("Mailtrap delivery failed for notification type={} registrationId={} status={} cause={}",
						event.type(),
						event.registrationId(),
						statusCode,
						exception.getClass().getSimpleName());
				return DeliveryResult.FAILED;
			} catch (RuntimeException exception) {
				sentNotifications.remove(key);
				log.warn("Mailtrap delivery failed for notification type={} registrationId={} cause={}",
						event.type(),
						event.registrationId(),
						exception.getClass().getSimpleName());
				return DeliveryResult.FAILED;
			}
		}
		sentNotifications.remove(key);
		return DeliveryResult.FAILED;
	}

	private static long resolveRetryDelayMs(
			RestClientResponseException exception,
			int attempt,
			long baseDelayMs) {
		if (baseDelayMs <= 0) {
			return 0L;
		}
		var headers = exception.getResponseHeaders();
		if (headers != null) {
			String retryAfter = headers.getFirst("Retry-After");
			if (retryAfter != null && !retryAfter.isBlank()) {
				try {
					long seconds = Long.parseLong(retryAfter.strip());
					if (seconds > 0) {
						return Math.min(seconds * 1000L, 30_000L);
					}
				} catch (NumberFormatException ignored) {
				}
			}
		}
		return Math.min(baseDelayMs * attempt, 15_000L);
	}

	private static void sleepBeforeRetry(long millis) {
		if (millis <= 0) {
			return;
		}
		try {
			Thread.sleep(millis);
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
		}
	}

	private static String buildSubject(RegistrationNotificationEvent event) {
		return switch (event.type()) {
			case CONFIRMED -> "Registration confirmed: " + event.eventTitle();
			case WAITLISTED -> "Waitlist confirmation: " + event.eventTitle();
			case PROMOTED -> "Spot confirmed: " + event.eventTitle();
			case ATTENDEE_CANCELLED, STAFF_CANCELLED -> "Registration cancelled: " + event.eventTitle();
		};
	}

	private static EmailContent buildEmailContent(
			RegistrationNotificationEvent event,
			String ticketLookupUrl) {
		return switch (event.type()) {
			case CONFIRMED -> new EmailContent(
					"You're registered!",
					"Your registration is confirmed and your spot is reserved.",
					"Next steps: Use Retrieve Ticket with your ticket code and registered email address "
							+ "or mobile number to view your QR pass for check-in.",
					ticketLookupUrl,
					"Retrieve Ticket",
					null);
			case WAITLISTED -> {
				String positionText = event.waitlistPosition() != null
						? "Current waitlist position: #" + event.waitlistPosition()
						: null;
				yield new EmailContent(
						"You're on the waitlist!",
						"You have been added to the waitlist for this event. Please note that confirmation is not guaranteed.",
						"If a spot opens, you will be promoted automatically or by event staff and notified by email.",
						null,
						null,
						positionText);
			}
			case PROMOTED -> new EmailContent(
					"Your spot is confirmed!",
					"Good news: a spot opened up and your registration has been promoted from the waitlist to CONFIRMED.",
					"Next steps: Use Retrieve Ticket with your ticket code and registered email address "
							+ "or mobile number to view your QR pass for check-in.",
					ticketLookupUrl,
					"Retrieve Ticket",
					null);
			case ATTENDEE_CANCELLED -> new EmailContent(
					"Registration cancelled.",
					"Your registration for this event has been cancelled as requested.",
					"If your plans change, you may register again while the event is still accepting registrations and capacity permits.",
					null,
					null,
					null);
			case STAFF_CANCELLED -> new EmailContent(
					"Your registration was cancelled.",
					"Your registration for this event has been cancelled by event staff.",
					"Please contact the event organizer if you have any questions about this change.",
					null,
					null,
					null);
		};
	}

	private static String renderTextEmail(RegistrationNotificationEvent event, EmailContent content) {
		String formattedStart = EVENT_TIME_FORMAT.format(event.eventStartsAt().atZone(EVENT_ZONE));
		StringBuilder text = new StringBuilder();
		text.append("avante — Events move forward.\n\n");
		text.append(content.heading()).append("\n\n");
		text.append("Hello ").append(event.attendeeName()).append(",\n\n");
		text.append(content.intro()).append("\n\n");

		if (content.highlightLine() != null) {
			text.append(content.highlightLine()).append("\n\n");
		}

		text.append("Event Details\n");
		text.append("Event: ").append(event.eventTitle()).append("\n");
		text.append("Venue: ").append(event.eventVenue()).append("\n");
		text.append("Starts: ").append(formattedStart).append("\n\n");
		text.append(content.nextSteps()).append("\n");

		if (content.ctaUrl() != null && content.ctaLabel() != null) {
			text.append("\n").append(content.ctaLabel()).append(": ").append(content.ctaUrl()).append("\n");
		}

		text.append("\n—\navante · Events move forward.");
		return text.toString();
	}

	private static String renderHtmlEmail(RegistrationNotificationEvent event, EmailContent content) {
		String name = HtmlUtils.htmlEscape(event.attendeeName());
		String title = HtmlUtils.htmlEscape(event.eventTitle());
		String venue = HtmlUtils.htmlEscape(event.eventVenue());
		String starts = HtmlUtils.htmlEscape(
				EVENT_TIME_FORMAT.format(event.eventStartsAt().atZone(EVENT_ZONE)));
		String heading = HtmlUtils.htmlEscape(content.heading());
		String intro = HtmlUtils.htmlEscape(content.intro());
		String nextSteps = HtmlUtils.htmlEscape(content.nextSteps());

		String highlightHtml = "";
		if (content.highlightLine() != null) {
			String escapedHighlight = HtmlUtils.htmlEscape(content.highlightLine());
			highlightHtml = "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
					+ "style=\"margin:0 0 20px 0;\">"
					+ "<tr><td style=\"background-color:" + COLOR_ICE + ";border-left:4px solid " + COLOR_CYAN + ";"
					+ "border-radius:6px;padding:12px 16px;font-size:14px;font-weight:600;color:" + COLOR_NAVY + ";\">"
					+ escapedHighlight
					+ "</td></tr></table>";
		}

		String ctaHtml = "";
		if (content.ctaUrl() != null && content.ctaLabel() != null) {
			String escapedUrl = HtmlUtils.htmlEscape(content.ctaUrl());
			String escapedLabel = HtmlUtils.htmlEscape(content.ctaLabel());
			ctaHtml = "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:24px 0 4px 0;\">"
					+ "<tr><td style=\"background-color:" + COLOR_NAVY + ";border-radius:8px;\">"
					+ "<a href=\"" + escapedUrl + "\" target=\"_blank\" rel=\"noopener\" "
					+ "style=\"display:inline-block;padding:12px 22px;font-size:14px;font-weight:600;"
					+ "color:#FFFFFF;text-decoration:none;\">"
					+ escapedLabel
					+ "</a></td></tr></table>";
		}

		return "<!DOCTYPE html>"
				+ "<html lang=\"en\"><head><meta charset=\"UTF-8\"/>"
				+ "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\"/></head>"
				+ "<body style=\"margin:0;padding:0;background-color:" + COLOR_ICE + ";"
				+ "font-family:'Segoe UI',Arial,sans-serif;color:" + COLOR_NAVY + ";\">"
				+ "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
				+ "style=\"background-color:" + COLOR_ICE + ";padding:32px 16px;\">"
				+ "<tr><td align=\"center\">"
				+ "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
				+ "style=\"max-width:600px;background-color:#FFFFFF;border:1px solid " + COLOR_BORDER + ";"
				+ "border-radius:12px;overflow:hidden;\">"
				+ "<tr><td style=\"background-color:" + COLOR_NAVY + ";border-top:4px solid " + COLOR_CYAN + ";"
				+ "padding:22px 28px;\">"
				+ "<div style=\"font-size:22px;font-weight:700;color:#FFFFFF;letter-spacing:-0.02em;line-height:1.2;\">avante</div>"
				+ "<div style=\"margin-top:4px;font-size:12px;font-weight:600;color:" + COLOR_CYAN + ";\">Events move forward.</div>"
				+ "</td></tr>"
				+ "<tr><td style=\"padding:32px 28px;\">"
				+ "<h1 style=\"margin:0 0 16px 0;font-size:22px;font-weight:700;color:" + COLOR_NAVY + ";line-height:1.3;\">"
				+ heading + "</h1>"
				+ "<p style=\"margin:0 0 12px 0;font-size:15px;color:" + COLOR_NAVY + ";line-height:1.6;\">Hello " + name + ",</p>"
				+ "<p style=\"margin:0 0 20px 0;font-size:15px;color:" + COLOR_TEXT_MUTED + ";line-height:1.6;\">" + intro + "</p>"
				+ highlightHtml
				+ "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
				+ "style=\"margin:0 0 20px 0;background-color:" + COLOR_ICE + ";border:1px solid " + COLOR_BORDER + ";"
				+ "border-radius:8px;\">"
				+ "<tr><td style=\"padding:16px 20px;\">"
				+ "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\">"
				+ renderDetailRow("Event", title, false)
				+ renderDetailRow("Venue", venue, true)
				+ renderDetailRow("Starts", starts, true)
				+ "</table>"
				+ "</td></tr></table>"
				+ "<p style=\"margin:0;font-size:14px;color:" + COLOR_TEXT_MUTED + ";line-height:1.6;\">" + nextSteps + "</p>"
				+ ctaHtml
				+ "</td></tr>"
				+ "<tr><td style=\"background-color:" + COLOR_ICE + ";border-top:1px solid " + COLOR_BORDER + ";"
				+ "padding:16px 28px;font-size:12px;color:" + COLOR_TEXT_MUTED + ";\">"
				+ "avante &middot; Events move forward."
				+ "</td></tr>"
				+ "</table>"
				+ "</td></tr></table></body></html>";
	}

	private static String renderDetailRow(String label, String escapedValue, boolean topSpacing) {
		String paddingTop = topSpacing ? "padding-top:8px;" : "";
		return "<tr>"
				+ "<td valign=\"top\" style=\"" + paddingTop + "width:72px;font-size:13px;font-weight:600;color:" + COLOR_TEXT_MUTED + ";\">"
				+ label + "</td>"
				+ "<td valign=\"top\" style=\"" + paddingTop + "font-size:14px;font-weight:600;color:" + COLOR_NAVY + ";\">"
				+ escapedValue + "</td>"
				+ "</tr>";
	}

	private record NotificationKey(Long registrationId, NotificationType type) {
	}

	private record EmailContent(
			String heading,
			String intro,
			String nextSteps,
			String ctaUrl,
			String ctaLabel,
			String highlightLine) {
	}

	private record MailtrapSendRequest(
			MailtrapAddress from,
			List<MailtrapRecipient> to,
			String subject,
			String text,
			String html) {
	}

	private record MailtrapAddress(String email, String name) {
	}

	private record MailtrapRecipient(String email) {
	}
}
