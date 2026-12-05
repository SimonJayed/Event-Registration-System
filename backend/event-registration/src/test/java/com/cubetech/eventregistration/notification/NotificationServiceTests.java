package com.cubetech.eventregistration.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class NotificationServiceTests {

	@Test
	void returnsDisabledAndDoesNotSendWhenMailIsDisabledOrSenderMissing() {
		NotificationProperties props = new NotificationProperties();
		props.setEnabled(false);
		props.setFrom("no-reply@avante.test");

		JavaMailSender mailSender = mock(JavaMailSender.class);
		NotificationService service = new NotificationService(props, providerOf(mailSender));

		NotificationService.DeliveryResult result = service.send(sampleEvent(1L, NotificationType.CONFIRMED, null));
		assertEquals(NotificationService.DeliveryResult.DISABLED, result);
		verifyNoInteractions(mailSender);

		props.setEnabled(true);
		NotificationService noSenderService = new NotificationService(props, providerOf(null));
		assertEquals(
				NotificationService.DeliveryResult.DISABLED,
				noSenderService.send(sampleEvent(2L, NotificationType.CONFIRMED, null)));
	}

	@Test
	void suppressesDuplicateNotificationsForSameRegistrationAndType() {
		NotificationProperties props = new NotificationProperties();
		props.setEnabled(true);
		props.setFrom("no-reply@avante.test");

		JavaMailSender mailSender = mock(JavaMailSender.class);
		NotificationService service = new NotificationService(props, providerOf(mailSender));

		RegistrationNotificationEvent event = sampleEvent(10L, NotificationType.WAITLISTED, 3);
		assertEquals(NotificationService.DeliveryResult.SENT, service.send(event));
		assertEquals(NotificationService.DeliveryResult.DUPLICATE, service.send(event));

		ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender, times(1)).send(captor.capture());
		String text = captor.getValue().getText();
		assertTrue(text.contains("#3"));
		assertTrue(text.contains("confirmation is not guaranteed"));
		assertFalse(text.contains("ERS-"));
	}

	@Test
	void isolatesMailDeliveryExceptions() {
		NotificationProperties props = new NotificationProperties();
		props.setEnabled(true);
		props.setFrom("no-reply@avante.test");

		JavaMailSender mailSender = mock(JavaMailSender.class);
		doThrow(new MailSendException("SMTP unreachable")).when(mailSender).send(any(SimpleMailMessage.class));
		NotificationService service = new NotificationService(props, providerOf(mailSender));

		NotificationService.DeliveryResult result = service.send(sampleEvent(20L, NotificationType.PROMOTED, null));
		assertEquals(NotificationService.DeliveryResult.FAILED, result);
	}

	@SuppressWarnings("unchecked")
	private static ObjectProvider<JavaMailSender> providerOf(JavaMailSender sender) {
		ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
		when(provider.getIfAvailable()).thenReturn(sender);
		return provider;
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
