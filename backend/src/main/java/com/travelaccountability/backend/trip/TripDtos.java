package com.travelaccountability.backend.trip;

import com.travelaccountability.backend.budget.BudgetTier;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class TripDtos {

	private TripDtos() {
	}

	/**
	 * @param generateBudget when true, budget items are created from the deterministic estimate for {@code budgetTier}
	 * @param reservePercent emergency reserve fraction used for generation (default 0.10)
	 */
	public record CreateTripRequest(
			@NotBlank @Size(max = 200) String title,
			@NotBlank @Size(max = 150) String destinationName,
			@Size(max = 100) String destinationCountry,
			@NotNull LocalDate startDate,
			@NotNull LocalDate endDate,
			@NotNull @Min(1) @Max(100) Integer travelerCount,
			@NotNull TravelMode travelMode,
			@NotNull AccommodationTier accommodationTier,
			@NotNull BudgetTier budgetTier,
			@DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal totalBudgetCap,
			@Pattern(regexp = "^[A-Za-z]{3}$", message = "must be a 3-letter ISO currency code") String currencyCode,
			Boolean generateBudget,
			@DecimalMin("0.00") @Max(1) BigDecimal reservePercent,
			@DecimalMin("-90.0") @jakarta.validation.constraints.DecimalMax("90.0") Double destinationLat,
			@DecimalMin("-180.0") @jakarta.validation.constraints.DecimalMax("180.0") Double destinationLng,
			/** Default true: create the dependency-aware starter task timeline. */
			Boolean autoGenerateTasks) {
	}

	public record UpdateStatusRequest(@NotNull TripStatus status) {
	}

	public record TripResponse(long id, String title, String destinationName, String destinationCountry,
			LocalDate startDate, LocalDate endDate, int travelerCount, TravelMode travelMode,
			AccommodationTier accommodationTier, BudgetTier budgetTier, BigDecimal totalBudgetCap,
			String currencyCode, TripStatus status, Instant createdAt, Double destinationLat, Double destinationLng) {

		public static TripResponse of(Trip t) {
			return new TripResponse(t.getId(), t.getTitle(), t.getDestinationName(), t.getDestinationCountry(),
					t.getStartDate(), t.getEndDate(), t.getTravelerCount(), t.getTravelMode(),
					t.getAccommodationTier(), t.getBudgetTier(), t.getTotalBudgetCap(), t.getCurrencyCode(),
					t.getStatus(), t.getCreatedAt(), t.getDestinationLat(), t.getDestinationLng());
		}
	}
}
