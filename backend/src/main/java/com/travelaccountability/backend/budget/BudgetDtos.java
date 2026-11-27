package com.travelaccountability.backend.budget;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public final class BudgetDtos {

	private BudgetDtos() {
	}

	/** Pre-creation preview of the four-tier estimate (trip wizard). Nothing is stored. */
	public record PreviewRequest(@NotNull java.time.LocalDate startDate, @NotNull java.time.LocalDate endDate,
			@NotNull @jakarta.validation.constraints.Min(1) @Max(100) Integer travelerCount,
			@NotNull com.travelaccountability.backend.trip.TravelMode travelMode,
			@NotNull com.travelaccountability.backend.trip.AccommodationTier accommodationTier,
			@jakarta.validation.constraints.Pattern(regexp = "^[A-Za-z]{3}$", message = "must be a 3-letter ISO currency code") String currencyCode,
			@DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal totalBudgetCap,
			@DecimalMin("0.00") @Max(1) BigDecimal reservePercent) {
	}

	/** All fields optional; the preview uses the trip's own parameters. */
	public record EstimateRequest(@DecimalMin("0.00") @Max(1) BigDecimal reservePercent) {
	}

	public record EstimateResponse(BudgetEstimate estimate, BudgetTier tripBudgetTier,
			BudgetTier highestAffordableTier) {
	}

	public record CreateItemRequest(@NotNull BudgetCategory category,
			@NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal plannedAmount,
			@DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal actualAmount,
			@Size(max = 255) String notes) {
	}

	public record UpdateItemRequest(@DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal plannedAmount,
			@DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal actualAmount,
			@Size(max = 255) String notes) {
	}

	public record ItemResponse(long id, BudgetCategory category, BigDecimal plannedAmount, BigDecimal actualAmount,
			String notes) {

		static ItemResponse of(BudgetItem i) {
			return new ItemResponse(i.getId(), i.getCategory(), i.getPlannedAmount(), i.getActualAmount(),
					i.getNotes());
		}
	}

	/**
	 * @param remainingCap     cap minus total actual spend; null when no cap is set
	 * @param reserveRemaining planned emergency reserve not yet spent (never negative)
	 */
	public record BudgetSummaryResponse(String currencyCode, BigDecimal totalBudgetCap, List<ItemResponse> items,
			BigDecimal totalPlanned, BigDecimal totalActual, BigDecimal reservePlanned, BigDecimal reserveActual,
			BigDecimal reserveRemaining, BigDecimal remainingCap, boolean plannedExceedsCap) {
	}
}
