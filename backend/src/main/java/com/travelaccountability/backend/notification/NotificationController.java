package com.travelaccountability.backend.notification;

import com.travelaccountability.backend.notification.NotificationDtos.DispatchAlertsResponse;
import com.travelaccountability.backend.notification.NotificationDtos.NotificationResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class NotificationController {

	private final NotificationService notifications;
	private final AlertService alerts;

	public NotificationController(NotificationService notifications, AlertService alerts) {
		this.notifications = notifications;
		this.alerts = alerts;
	}

	@GetMapping("/api/v1/notifications")
	public List<NotificationResponse> list() {
		return notifications.listForCurrentUser().stream().map(NotificationResponse::of).toList();
	}

	@PostMapping("/api/v1/trips/{tripId}/notifications/dispatch-alerts")
	public DispatchAlertsResponse dispatchAlerts(@PathVariable long tripId) {
		return alerts.dispatchAlerts(tripId);
	}
}
