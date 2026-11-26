package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.task.TaskStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Transparent readiness result.
 *
 * @param score                   0-100, rounded to one decimal
 * @param atRisk                  the strategy's binary verdict: departure readiness is in danger
 * @param factors                 itemised score contributions (empty for strategies without factors)
 * @param assessments             per-task findings for unresolved tasks
 * @param criticalIncompleteTasks unresolved mandatory tasks that block downstream work or sit on the critical path
 * @param budgetShortfall         unfunded part of the remaining task cost (zero if none)
 * @param scoreCapApplied         true when a hard blocker lowered the weighted score to a cap
 */
public record ReadinessReport(String strategy, double score, ReadinessBand band, boolean atRisk,
		List<ReadinessFactor> factors, List<TaskAssessment> assessments, List<TaskAssessment> criticalIncompleteTasks,
		BigDecimal budgetShortfall, boolean scoreCapApplied) {

	public enum ReadinessBand {
		ON_TRACK, AT_RISK, OFF_TRACK;

		public static ReadinessBand of(double score) {
			if (score >= 80.0) {
				return ON_TRACK;
			}
			return score >= 50.0 ? AT_RISK : OFF_TRACK;
		}
	}

	/** One line of the score breakdown: {@code contribution = weight * value * 100}. */
	public record ReadinessFactor(String name, double weight, double value, double contribution, String explanation) {
	}

	/**
	 * @param earliestFinish        earliest possible completion given today and prerequisites
	 * @param floatDays             days between earliest finish and latest allowed finish; negative = infeasible
	 * @param infeasible            deadline (or departure) can no longer be met
	 * @param overdue               nominal deadline already passed
	 */
	public record TaskAssessment(long taskId, String title, boolean mandatory, TaskStatus effectiveStatus,
			LocalDate deadline, LocalDate effectiveStartDeadline, LocalDate earliestFinish, int floatDays,
			boolean infeasible, boolean overdue, boolean blocksDownstream, boolean onCriticalPath) {
	}

	/** Tasks that will miss their deadline although the deadline itself has not yet passed. */
	public List<TaskAssessment> silentlyInfeasibleTasks() {
		return assessments.stream().filter(a -> a.mandatory() && a.infeasible() && !a.overdue()).toList();
	}
}
