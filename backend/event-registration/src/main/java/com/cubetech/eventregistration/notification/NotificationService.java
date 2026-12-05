package com.cubetech.eventregistration.notification;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@EnableConfigurationProperties(NotificationProperties.class)
public class NotificationService {

	private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
	private static final ZoneId EVENT_ZONE = ZoneId.of("Asia/Manila");
	private static final DateTimeFormatter EVENT_TIME_FORMAT =
			DateTimeFormatter.ofPattern("MMM d, yyyy 'at' h:mm a 'PHT'", Locale.ENGLISH);
	private static final int MAX_DEDUP_KEYS = 10_000;

	public enum DeliveryResult {
		SENT,
		DISABLED,
		DUPLICATE,
		FAILED
	}

	private final NotificationProperties properties;
	private final ObjectProvider<JavaMailSender> mailSenderProvider;
	private final Set<NotificationKey> sentNotifications = ConcurrentHashMap.newKeySet();

	public NotificationService(
			NotificationProperties properties,
			ObjectProvider<JavaMailSender> mailSenderProvider) {
		this.properties = properties;
		this.mailSenderProvider = mailSenderProvider;
	}

	public DeliveryResult send(RegistrationNotificationEvent event) {
		JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
		if (!properties.isEnabled()
				|| mailSender == null
				|| properties.getFrom() == null
				|| properties.getFrom().isBlank()) {
			log.debug("Email delivery skipped (SMTP disabled or unconfigured) for notification type={} registrationId={}",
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

		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(properties.getFrom().strip());
		message.setTo(event.recipientEmail());
		message.setSubject(buildSubject(event));
		message.setText(buildBody(event));

		try {
			mailSender.send(message);
			return DeliveryResult.SENT;
		} catch (RuntimeException exception) {
			log.warn("Email delivery failed for notification type={} registrationId={} cause={}",
					event.type(),
					event.registrationId(),
					exception.getClass().getSimpleName());
			return DeliveryResult.FAILED;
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

	private static String buildBody(RegistrationNotificationEvent event) {
		String formattedStart = EVENT_TIME_FORMAT.format(event.eventStartsAt().atZone(EVENT_ZONE));
		String eventDetails = "Event: " + event.eventTitle() + "\n"
				+ "Venue: " + event.eventVenue() + "\n"
				+ "Starts: " + formattedStart + "\n\n";

		return switch (event.type()) {
			case CONFIRMED -> "Hello " + event.attendeeName() + ",\n\n"
					+ "Your registration is confirmed.\n\n"
					+ eventDetails
					+ "Next steps: Visit the Retrieve Ticket page and enter your ticket code along with "
					+ "this email address or your registered mobile number to view your QR pass.\n\n"
					+ "avante";
			case WAITLISTED -> {
				String positionLine = event.waitlistPosition() != null
						? "Current waitlist position: #" + event.waitlistPosition() + "\n"
						: "";
				yield "Hello " + event.attendeeName() + ",\n\n"
						+ "You have been added to the waitlist for this event. "
						+ "Please note that confirmation is not guaranteed.\n"
						+ positionLine + "\n"
						+ eventDetails
						+ "Next steps: If a spot opens, you may be promoted automatically or by event staff. "
						+ "You can check your current status on the Retrieve Ticket page.\n\n"
						+ "avante";
			}
			case PROMOTED -> "Hello " + event.attendeeName() + ",\n\n"
					+ "Good news: a spot opened up and your registration has been promoted from the waitlist to CONFIRMED.\n\n"
					+ eventDetails
					+ "Next steps: Visit the Retrieve Ticket page with your ticket code and email address "
					+ "or mobile number to view your QR pass for check-in.\n\n"
					+ "avante";
			case ATTENDEE_CANCELLED -> "Hello " + event.attendeeName() + ",\n\n"
					+ "Your registration for this event has been cancelled as requested.\n\n"
					+ eventDetails
					+ "If you plan to attend later, you may register again while spots are available.\n\n"
					+ "avante";
			case STAFF_CANCELLED -> "Hello " + event.attendeeName() + ",\n\n"
					+ "Your registration for this event has been cancelled by event staff.\n\n"
					+ eventDetails
					+ "Please contact the event organizer if you have any questions.\n\n"
					+ "avante";
		};
	}

	private record NotificationKey(Long registrationId, NotificationType type) {
	}
}
