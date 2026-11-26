package com.travelaccountability.backend.feedback;

import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "trip_feedback", uniqueConstraints = @UniqueConstraint(name = "uk_trip_feedback_trip", columnNames = "trip_id"))
public class TripFeedback {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "trip_id", nullable = false)
	private Trip trip;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Column(name = "readiness_accuracy_rating", nullable = false)
	private int readinessAccuracyRating;

	@Column(name = "usefulness_rating", nullable = false)
	private int usefulnessRating;

	@Column(name = "comments", columnDefinition = "TEXT")
	private String comments;

	@JdbcTypeCode(SqlTypes.TIMESTAMP)
	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected TripFeedback() {
	}

	public TripFeedback(Trip trip, User user, int readinessAccuracyRating, int usefulnessRating, String comments) {
		this.trip = trip;
		this.user = user;
		this.readinessAccuracyRating = readinessAccuracyRating;
		this.usefulnessRating = usefulnessRating;
		this.comments = comments;
	}

	@PrePersist
	void onCreate() {
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}

	public Long getId() { return id; }
	public Trip getTrip() { return trip; }
	public User getUser() { return user; }
	public int getReadinessAccuracyRating() { return readinessAccuracyRating; }
	public int getUsefulnessRating() { return usefulnessRating; }
	public String getComments() { return comments; }
	public Instant getCreatedAt() { return createdAt; }
}
