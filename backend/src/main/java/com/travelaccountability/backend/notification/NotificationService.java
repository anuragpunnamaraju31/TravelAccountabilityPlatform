package com.travelaccountability.backend.notification;

import com.travelaccountability.backend.common.ApiException;
import com.travelaccountability.backend.notification.NotificationProvider.DeliveryOutcome;
import com.travelaccountability.backend.notification.NotificationProvider.NotificationMessage;
import com.travelaccountability.backend.security.CurrentUser;
import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.user.User;
import com.travelaccountability.backend.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records every notification and hands it to the provider for its channel. */
@Service
public class NotificationService {

	private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

	private final NotificationRepository notifications;
	private final UserRepository users;
	private final Map<NotificationChannel, NotificationProvider> providers = new EnumMap<>(NotificationChannel.class);
	private final Clock clock;

	public NotificationService(NotificationRepository notifications, UserRepository users,
			List<NotificationProvider> providers, Clock clock) {
		this.notifications = notifications;
		this.users = users;
		this.clock = clock;
		providers.forEach(p -> this.providers.put(p.channel(), p));
	}

	/** Sends to the authenticated user over {@code channel}. A delivery failure is recorded, not thrown. */
	@Transactional
	public Notification send(Trip trip, NotificationChannel channel, String subject, String body) {
		User user = users.findById(CurrentUser.id())
				.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found."));
		Instant now = Instant.now(clock);
		Notification n = notifications.save(new Notification(user, trip, channel, truncate(subject, 200), body, now));

		NotificationProvider provider = providers.get(channel);
		if (provider == null) {
			n.setStatus(NotificationStatus.FAILED);
			log.warn("No provider registered for channel {}", channel);
		} else {
			try {
				DeliveryOutcome outcome = provider
						.deliver(new NotificationMessage(n.getId(), user.getEmail(), n.getSubject(), n.getBody()));
				n.setStatus(outcome == DeliveryOutcome.SENT ? NotificationStatus.SENT : NotificationStatus.LOGGED);
				if (outcome == DeliveryOutcome.SENT) {
					n.setSentAt(Instant.now(clock));
				}
			} catch (RuntimeException e) {
				n.setStatus(NotificationStatus.FAILED);
				log.warn("Notification {} delivery failed: {}", n.getId(), e.getClass().getSimpleName());
			}
		}
		return notifications.save(n);
	}

	@Transactional(readOnly = true)
	public List<Notification> listForCurrentUser() {
		return notifications.findByUserId(CurrentUser.id()).stream()
				.sorted(Comparator.comparing(Notification::getScheduledFor).reversed()
						.thenComparing(Notification::getId, Comparator.reverseOrder()))
				.toList();
	}

	private static String truncate(String s, int max) {
		return s.length() <= max ? s : s.substring(0, max - 1) + "…";
	}
}
