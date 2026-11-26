package com.travelaccountability.backend.notification;

import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "notifications")
public class Notification {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "trip_id")
	private Trip trip;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "channel", nullable = false, length = 30)
	private NotificationChannel channel;

	@Column(name = "subject", nullable = false, length = 200)
	private String subject;

	@Column(name = "body", nullable = false, columnDefinition = "TEXT")
	private String body;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 30)
	private NotificationStatus status;

	@JdbcTypeCode(SqlTypes.TIMESTAMP)
	@Column(name = "scheduled_for", nullable = false)
	private Instant scheduledFor;

	@JdbcTypeCode(SqlTypes.TIMESTAMP)
	@Column(name = "sent_at")
	private Instant sentAt;

	protected Notification() {
	}

	public Notification(User user, Trip trip, NotificationChannel channel, String subject, String body,
			Instant scheduledFor) {
		this.user = user;
		this.trip = trip;
		this.channel = channel;
		this.subject = subject;
		this.body = body;
		this.scheduledFor = scheduledFor;
		this.status = NotificationStatus.PENDING;
	}

	public Long getId() { return id; }
	public User getUser() { return user; }
	public Trip getTrip() { return trip; }
	public NotificationChannel getChannel() { return channel; }
	public String getSubject() { return subject; }
	public String getBody() { return body; }
	public NotificationStatus getStatus() { return status; }
	public void setStatus(NotificationStatus status) { this.status = status; }
	public Instant getScheduledFor() { return scheduledFor; }
	public Instant getSentAt() { return sentAt; }
	public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
}
