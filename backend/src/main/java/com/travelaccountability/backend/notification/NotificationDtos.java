package com.travelaccountability.backend.notification;

import java.time.Instant;
import java.util.List;

public final class NotificationDtos {

	private NotificationDtos() {
	}

	public record NotificationResponse(long id, Long tripId, NotificationChannel channel, String subject, String body,
			NotificationStatus status, Instant scheduledFor, Instant sentAt) {

		static NotificationResponse of(Notification n) {
			return new NotificationResponse(n.getId(), n.getTrip() == null ? null : n.getTrip().getId(), n.getChannel(),
					n.getSubject(), n.getBody(), n.getStatus(), n.getScheduledFor(), n.getSentAt());
		}
	}

	/** {@code notification} is null when nothing needed attention, in which case nothing is sent. */
	public record DispatchAlertsResponse(int alertCount, List<String> alerts, NotificationResponse notification) {
	}
}
