package com.travelaccountability.backend.budget;

import com.travelaccountability.backend.common.CurrencyMismatchException;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/** Result of the budget engine: one breakdown per tier, each covering all seven categories. */
public record BudgetEstimate(String currencyCode, Map<BudgetTier, TierBreakdown> tiers) {

	/** One tier's itemised amounts; {@code total} is exactly the sum of {@code byCategory}. */
	public record TierBreakdown(BudgetTier tier, Map<BudgetCategory, BigDecimal> byCategory, BigDecimal total) {
	}

	/**
	 * The most expensive tier whose total fits within {@code cap}; empty if even MINIMUM does not
	 * fit, or the cap is zero.
	 *
	 * @throws CurrencyMismatchException if {@code capCurrency} differs from this estimate's currency
	 * @throws IllegalArgumentException  if the cap is negative
	 */
	public Optional<BudgetTier> highestAffordableTier(BigDecimal cap, String capCurrency) {
		if (!currencyCode.equalsIgnoreCase(capCurrency)) {
			throw new CurrencyMismatchException(currencyCode, capCurrency);
		}
		if (cap.signum() < 0) {
			throw new IllegalArgumentException("cap must not be negative");
		}
		BudgetTier best = null;
		for (BudgetTier tier : BudgetTier.values()) {
			if (tiers.get(tier).total().compareTo(cap) <= 0) {
				best = tier;
			}
		}
		return Optional.ofNullable(best);
	}
}
