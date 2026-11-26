package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.task.DependencyEdge;
import com.travelaccountability.backend.task.TaskNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Everything a readiness strategy or recovery planner needs. Plain data: no entities, no clock. */
public record ReadinessInput(LocalDate today, LocalDate departure, List<TaskNode> tasks, List<DependencyEdge> edges,
		BudgetPosition budget) {

	/** Estimated cost of all unresolved tasks, optional ones included (skipping an optional task frees its cost). */
	public BigDecimal remainingTaskCost() {
		return tasks.stream()
				.filter(t -> !t.resolved())
				.map(TaskNode::estimatedCost)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}
}
