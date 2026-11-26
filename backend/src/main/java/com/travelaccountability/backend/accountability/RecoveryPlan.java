package com.travelaccountability.backend.accountability;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Result of recovery planning. Actions are SUGGESTIONS evaluated independently against the same
 * reserve; nothing is applied until the traveller confirms it through the normal deterministic path.
 */
public record RecoveryPlan(List<RecoveryAction> feasible, List<RejectedAction> rejected) {

	public enum RecoveryActionType {
		EXPEDITE_PREREQUISITE, RESCHEDULE_DEPENDENT, DROP_OPTIONAL_TASK, REALLOCATE_RESERVE_BUDGET
	}

	/**
	 * @param taskId            task the action targets; null for budget-only actions
	 * @param reserveCost       money drawn from the emergency reserve if applied
	 * @param budgetRelief      money made available for tasks (dropped task cost, or reserve moved)
	 * @param newDeadline       proposed deadline for RESCHEDULE_DEPENDENT, otherwise null
	 * @param leadDaysSaved     lead days removed by EXPEDITE_PREREQUISITE, otherwise 0
	 * @param fullyResolves     whether this action alone clears the issue it addresses (all schedule
	 *                          infeasibility, or the whole budget shortfall)
	 */
	public record RecoveryAction(RecoveryActionType type, Long taskId, String description, BigDecimal reserveCost,
			BigDecimal budgetRelief, LocalDate newDeadline, int leadDaysSaved, boolean fullyResolves) {
	}

	public record RejectedAction(RecoveryActionType type, Long taskId, String reason) {
	}
}
