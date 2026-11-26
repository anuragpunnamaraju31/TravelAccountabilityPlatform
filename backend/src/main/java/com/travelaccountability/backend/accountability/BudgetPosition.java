package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.common.MoneyUtil;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * A trip's money position in a single currency, as consumed by the readiness and recovery engines.
 *
 * @param cap              total budget cap, or null when the traveller has not set one
 * @param spent            total actually spent so far
 * @param reserveRemaining emergency reserve not yet spent; held back from task funding unless reallocated
 */
public record BudgetPosition(String currencyCode, BigDecimal cap, BigDecimal spent, BigDecimal reserveRemaining) {

	public BudgetPosition {
		if (currencyCode == null || currencyCode.isBlank()) {
			throw new IllegalArgumentException("currencyCode is required");
		}
		Objects.requireNonNull(spent, "spent");
		Objects.requireNonNull(reserveRemaining, "reserveRemaining");
		if (cap != null && cap.signum() < 0) {
			throw new IllegalArgumentException("cap must not be negative");
		}
		if (spent.signum() < 0 || reserveRemaining.signum() < 0) {
			throw new IllegalArgumentException("spent and reserveRemaining must not be negative");
		}
	}

	public static BudgetPosition unlimited(String currencyCode) {
		return new BudgetPosition(currencyCode, null, MoneyUtil.ZERO, MoneyUtil.ZERO);
	}

	public boolean hasCap() {
		return cap != null;
	}

	/** Funds available for remaining tasks: cap - spent - reserve (may be negative). Null when there is no cap. */
	public BigDecimal availableForTasks() {
		return cap == null ? null : cap.subtract(spent).subtract(reserveRemaining);
	}

	/** How much of {@code required} cannot be funded outside the reserve; zero when there is no cap. */
	public BigDecimal shortfallFor(BigDecimal required) {
		if (cap == null) {
			return MoneyUtil.ZERO;
		}
		BigDecimal gap = required.subtract(availableForTasks());
		return gap.signum() > 0 ? MoneyUtil.round(gap) : MoneyUtil.ZERO;
	}
}
