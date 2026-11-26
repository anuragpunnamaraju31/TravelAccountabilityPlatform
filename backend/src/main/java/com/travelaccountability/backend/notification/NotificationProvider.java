package com.travelaccountability.backend.notification;

/**
 * Delivery channel abstraction. Add a channel (SMS, push, ...) by implementing this interface as a
 * Spring bean; {@link NotificationService} routes by {@link #channel()}.
 */
public interface NotificationProvider {

	NotificationChannel channel();

	/** @throws RuntimeException when delivery was attempted and failed */
	DeliveryOutcome deliver(NotificationMessage message);

	/** Content is not logged anywhere by the framework; {@code recipient} is a delivery address. */
	record NotificationMessage(long notificationId, String recipient, String subject, String body) {
	}

	enum DeliveryOutcome { SENT, LOGGED_ONLY }
}
