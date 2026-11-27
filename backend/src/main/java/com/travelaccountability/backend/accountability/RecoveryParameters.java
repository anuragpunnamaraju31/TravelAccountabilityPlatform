package com.travelaccountability.backend.accountability;

import java.math.BigDecimal;

/**
 * Assumptions behind expediting. Initial design choices, not empirical values (to be determined).
 *
 * @param expediteLeadReductionPercent share of a task's lead time removed by expediting (floored to whole days)
 * @param expediteCostPercent          surcharge as a percentage of the task's estimated cost
 * @param expediteMinimumFee           lower bound on the surcharge, so free tasks are not expedited for free
 */
public record RecoveryParameters(int expediteLeadReductionPercent, int expediteCostPercent,
		BigDecimal expediteMinimumFee) {

	public RecoveryParameters {
		if (expediteLeadReductionPercent < 1 || expediteLeadReductionPercent > 100) {
			throw new IllegalArgumentException("expediteLeadReductionPercent must be 1..100");
		}
		if (expediteCostPercent < 0 || expediteMinimumFee.signum() < 0) {
			throw new IllegalArgumentException("expedite costs must not be negative");
		}
	}

	/** Notional-currency defaults used by unit tests and the benchmark (their budgets are in notional units). */
	public static RecoveryParameters defaults() {
		return new RecoveryParameters(50, 50, new BigDecimal("50.00"));
	}

	/**
	 * Production defaults for Indian rupees: a rush/Tatkal-style expedite costs at least INR 500 even when the
	 * task has no recorded cost. Illustrative planning assumption, not a sourced fee (to be determined).
	 */
	public static RecoveryParameters inr() {
		return new RecoveryParameters(50, 50, new BigDecimal("500.00"));
	}
}
