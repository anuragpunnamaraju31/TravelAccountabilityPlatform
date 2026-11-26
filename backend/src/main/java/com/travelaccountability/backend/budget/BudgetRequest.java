package com.travelaccountability.backend.budget;

import com.travelaccountability.backend.trip.AccommodationTier;
import com.travelaccountability.backend.trip.TravelMode;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Inputs to the budget engine.
 *
 * @param currencyCode   ISO-4217 code the estimate is expressed in (the rate card must be in this currency)
 * @param durationDays   inclusive trip length in days (end - start + 1)
 * @param reservePercent emergency reserve as a fraction of the subtotal, 0..1 (0.10 = 10%)
 */
public record BudgetRequest(String currencyCode, int durationDays, int travelerCount, TravelMode travelMode,
		AccommodationTier accommodationTier, BigDecimal reservePercent) {

	public BudgetRequest {
		if (currencyCode == null || currencyCode.isBlank()) {
			throw new IllegalArgumentException("currencyCode is required");
		}
		if (durationDays < 1) {
			throw new IllegalArgumentException("durationDays must be at least 1");
		}
		if (travelerCount < 1) {
			throw new IllegalArgumentException("travelerCount must be at least 1");
		}
		Objects.requireNonNull(travelMode, "travelMode");
		Objects.requireNonNull(accommodationTier, "accommodationTier");
		Objects.requireNonNull(reservePercent, "reservePercent");
		if (reservePercent.signum() < 0 || reservePercent.compareTo(BigDecimal.ONE) > 0) {
			throw new IllegalArgumentException("reservePercent must be between 0 and 1");
		}
		currencyCode = currencyCode.trim().toUpperCase();
	}
}
