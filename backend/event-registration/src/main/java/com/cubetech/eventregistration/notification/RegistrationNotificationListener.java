package com.cubetech.eventregistration.notification;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class RegistrationNotificationListener {

	private final NotificationService notificationService;

	public RegistrationNotificationListener(NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onRegistrationNotification(RegistrationNotificationEvent event) {
		notificationService.send(event);
	}
}
