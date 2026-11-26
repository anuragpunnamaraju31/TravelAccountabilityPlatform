package com.travelaccountability.backend.task;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Immutable task snapshot consumed by the deterministic engines. */
public record TaskNode(long id, String title, TaskPriority priority, TaskStatus status, LocalDate deadline,
		int estimatedLeadDays, BigDecimal estimatedCost, boolean mandatory) {

	public TaskNode {
		if (estimatedLeadDays < 0) {
			throw new IllegalArgumentException("estimatedLeadDays must not be negative (task " + id + ")");
		}
		if (estimatedCost.signum() < 0) {
			throw new IllegalArgumentException("estimatedCost must not be negative (task " + id + ")");
		}
	}

	/** Done for planning purposes: completed, or deliberately skipped by the traveller. */
	public boolean resolved() {
		return status == TaskStatus.COMPLETED || status == TaskStatus.SKIPPED;
	}

	/** Nominal "must start by" date: deadline minus the estimated lead time. */
	public LocalDate effectiveStartDeadline() {
		return deadline.minusDays(estimatedLeadDays);
	}

	public TaskNode withLeadDays(int newLeadDays) {
		return new TaskNode(id, title, priority, status, deadline, newLeadDays, estimatedCost, mandatory);
	}

	public TaskNode withDeadline(LocalDate newDeadline) {
		return new TaskNode(id, title, priority, status, newDeadline, estimatedLeadDays, estimatedCost, mandatory);
	}
}
