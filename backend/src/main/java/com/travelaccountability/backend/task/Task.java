package com.travelaccountability.backend.task;

import com.travelaccountability.backend.trip.Trip;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "tasks")
public class Task {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "trip_id", nullable = false)
	private Trip trip;

	@Column(name = "title", nullable = false, length = 200)
	private String title;

	@Column(name = "description", columnDefinition = "TEXT")
	private String description;

	@Column(name = "task_type", nullable = false, length = 50)
	private String taskType;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "priority", nullable = false, length = 20)
	private TaskPriority priority;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 30)
	private TaskStatus status;

	@Column(name = "deadline", nullable = false)
	private LocalDate deadline;

	@Column(name = "estimated_lead_days", nullable = false)
	private int estimatedLeadDays = 1;

	@Column(name = "estimated_cost", nullable = false, precision = 12, scale = 2)
	private BigDecimal estimatedCost = BigDecimal.ZERO.setScale(2);

	@Column(name = "mandatory", nullable = false)
	private boolean mandatory = true;

	@JdbcTypeCode(SqlTypes.TIMESTAMP)
	@Column(name = "completed_at")
	private Instant completedAt;

	/** Proof of completion (PNR, booking id, policy number, confirmation note). Required for HIGH/CRITICAL mandatory tasks. */
	@Column(name = "verification_reference", length = 255)
	private String verificationReference;

	@JdbcTypeCode(SqlTypes.TIMESTAMP)
	@Column(name = "verified_at")
	private Instant verifiedAt;

	protected Task() {
	}

	public Task(Trip trip, String title, String taskType, TaskPriority priority, LocalDate deadline) {
		this.trip = trip;
		this.title = title;
		this.taskType = taskType;
		this.priority = priority;
		this.deadline = deadline;
		this.status = TaskStatus.PENDING;
	}

	public Long getId() { return id; }
	public Trip getTrip() { return trip; }
	public String getTitle() { return title; }
	public void setTitle(String title) { this.title = title; }
	public String getDescription() { return description; }
	public void setDescription(String description) { this.description = description; }
	public String getTaskType() { return taskType; }
	public TaskPriority getPriority() { return priority; }
	public void setPriority(TaskPriority priority) { this.priority = priority; }
	public TaskStatus getStatus() { return status; }
	public void setStatus(TaskStatus status) { this.status = status; }
	public LocalDate getDeadline() { return deadline; }
	public void setDeadline(LocalDate deadline) { this.deadline = deadline; }
	public int getEstimatedLeadDays() { return estimatedLeadDays; }
	public void setEstimatedLeadDays(int days) { this.estimatedLeadDays = days; }
	public BigDecimal getEstimatedCost() { return estimatedCost; }
	public void setEstimatedCost(BigDecimal cost) { this.estimatedCost = cost; }
	public boolean isMandatory() { return mandatory; }
	public void setMandatory(boolean mandatory) { this.mandatory = mandatory; }
	public Instant getCompletedAt() { return completedAt; }
	public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }

	public String getVerificationReference() { return verificationReference; }
	public Instant getVerifiedAt() { return verifiedAt; }
	public void setVerification(String reference, Instant verifiedAt) { this.verificationReference = reference; this.verifiedAt = verifiedAt; }

	/** Immutable snapshot used by the deterministic engines, which never touch JPA entities. */
	public TaskNode toNode() {
		return new TaskNode(id, title, priority, status, deadline, estimatedLeadDays, estimatedCost, mandatory);
	}
}
