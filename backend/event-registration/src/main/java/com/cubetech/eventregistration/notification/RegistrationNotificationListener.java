package com.cubetech.eventregistration.notification;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class RegistrationNotificationListener {

	private final NotificationService notificationService;
	private final NotificationProperties properties;
	private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "mailtrap-notification-worker");
		thread.setDaemon(true);
		return thread;
	});

	public RegistrationNotificationListener(
			NotificationService notificationService,
			NotificationProperties properties) {
		this.notificationService = notificationService;
		this.properties = properties;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onRegistrationNotification(RegistrationNotificationEvent event) {
		if (properties.isAsync()) {
			executor.execute(() -> notificationService.send(event));
		} else {
			notificationService.send(event);
		}
	}

	@PreDestroy
	void shutdown() {
		executor.shutdown();
	}
}
