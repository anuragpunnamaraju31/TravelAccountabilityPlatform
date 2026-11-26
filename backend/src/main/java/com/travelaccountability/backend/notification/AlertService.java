package com.travelaccountability.backend.notification;

import com.travelaccountability.backend.accountability.AccountabilityService;
import com.travelaccountability.backend.accountability.ReadinessReport;
import com.travelaccountability.backend.accountability.ReadinessReport.TaskAssessment;
import com.travelaccountability.backend.notification.NotificationDtos.DispatchAlertsResponse;
import com.travelaccountability.backend.notification.NotificationDtos.NotificationResponse;
import com.travelaccountability.backend.task.TaskStatus;
import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.trip.TripAccessService;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Turns the deterministic readiness findings into an accountability alert for the trip owner. */
@Service
public class AlertService {

	private final TripAccessService access;
	private final AccountabilityService accountability;
	private final NotificationService notifications;

	public AlertService(TripAccessService access, AccountabilityService accountability,
			NotificationService notifications) {
		this.access = access;
		this.accountability = accountability;
		this.notifications = notifications;
	}

	@Transactional
	public DispatchAlertsResponse dispatchAlerts(long tripId) {
		Trip trip = access.requireOwned(tripId);
		ReadinessReport report = accountability.assess(trip);

		List<String> alerts = new ArrayList<>();
		for (TaskAssessment a : report.assessments()) {
			if (!a.mandatory()) {
				continue;
			}
			if (a.overdue()) {
				alerts.add("OVERDUE: '" + a.title() + "' was due " + a.deadline() + ".");
			} else if (a.infeasible()) {
				alerts.add("AT RISK: '" + a.title() + "' can no longer finish by " + a.deadline()
						+ " (it needed to start by " + a.effectiveStartDeadline() + ").");
			} else if (a.effectiveStatus() == TaskStatus.BLOCKED) {
				alerts.add("BLOCKED: '" + a.title() + "' is waiting on an unfinished prerequisite.");
			}
		}
		if (report.budgetShortfall().signum() > 0) {
			alerts.add("BUDGET: remaining tasks exceed available funds by " + report.budgetShortfall() + " "
					+ trip.getCurrencyCode() + ".");
		}
		if (alerts.isEmpty()) {
			return new DispatchAlertsResponse(0, List.of(), null);
		}
		String subject = trip.getTitle() + ": " + alerts.size() + " item(s) need attention";
		String body = "Readiness score " + report.score() + " (" + report.band() + ").\n\n" + String.join("\n", alerts);
		Notification n = notifications.send(trip, NotificationChannel.EMAIL, subject, body);
		return new DispatchAlertsResponse(alerts.size(), alerts, NotificationResponse.of(n));
	}
}
