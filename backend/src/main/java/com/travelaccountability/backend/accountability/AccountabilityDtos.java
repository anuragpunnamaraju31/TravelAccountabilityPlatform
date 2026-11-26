package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryAction;
import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryActionType;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public final class AccountabilityDtos {

	private AccountabilityDtos() {
	}

	public record ReadinessResponse(long tripId, LocalDate evaluatedOn, LocalDate departure, long daysToDeparture,
			ReadinessReport report) {
	}

	public record RecoveryResponse(long tripId, LocalDate evaluatedOn, RecoveryPlan plan) {
	}

	/**
	 * The traveller's explicit choice of one suggested action. {@code confirmed} must be true; the server
	 * re-computes the plan and applies the action only if it is still feasible.
	 *
	 * @param taskId null for budget-only actions (REALLOCATE_RESERVE_BUDGET)
	 */
	public record ApplyRecoveryRequest(@NotNull RecoveryActionType type, Long taskId, @NotNull Boolean confirmed) {
	}

	public record ApplyRecoveryResponse(RecoveryAction applied, ReadinessResponse readiness) {
	}
}
