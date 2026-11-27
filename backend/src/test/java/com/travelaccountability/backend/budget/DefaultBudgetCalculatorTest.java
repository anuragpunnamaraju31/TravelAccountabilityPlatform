package com.travelaccountability.backend.budget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelaccountability.backend.budget.BudgetEstimate.TierBreakdown;
import com.travelaccountability.backend.common.CurrencyMismatchException;
import com.travelaccountability.backend.trip.AccommodationTier;
import com.travelaccountability.backend.trip.TravelMode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DefaultBudgetCalculatorTest {

	private final BudgetCalculator calculator = new DefaultBudgetCalculator(BudgetRateCard.notional());

	private static BudgetRequest request(int days, int travelers, TravelMode mode, AccommodationTier acc, String reserve) {
		return new BudgetRequest("eur", days, travelers, mode, acc, new BigDecimal(reserve));
	}

	@Test
	void returnsAllFourTiersEachWithAllSevenCategories() {
		BudgetEstimate estimate = calculator.calculate(request(5, 2, TravelMode.FLIGHT, AccommodationTier.STANDARD, "0.10"));

		assertThat(estimate.currencyCode()).isEqualTo("EUR");
		assertThat(estimate.tiers().keySet()).containsExactly(BudgetTier.values());
		for (TierBreakdown tier : estimate.tiers().values()) {
			assertThat(tier.byCategory().keySet()).containsExactly(BudgetCategory.values());
			BigDecimal sum = tier.byCategory().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
			assertThat(tier.total()).isEqualByComparingTo(sum);
		}
	}

	@Test
	void recommendedTierMatchesHandComputedFigures() {
		// 5 days (4 nights), 2 travellers (1 room), flight, standard accommodation, 10% reserve.
		TierBreakdown t = calculator.calculate(request(5, 2, TravelMode.FLIGHT, AccommodationTier.STANDARD, "0.10"))
				.tiers().get(BudgetTier.RECOMMENDED);

		assertThat(t.byCategory().get(BudgetCategory.TRANSPORTATION)).isEqualByComparingTo("800.00"); // 400*2
		assertThat(t.byCategory().get(BudgetCategory.ACCOMMODATION)).isEqualByComparingTo("360.00"); // 90*1*4
		assertThat(t.byCategory().get(BudgetCategory.FOOD)).isEqualByComparingTo("300.00"); // 30*2*5
		assertThat(t.byCategory().get(BudgetCategory.LOCAL_TRANSPORTATION)).isEqualByComparingTo("100.00"); // 10*2*5
		assertThat(t.byCategory().get(BudgetCategory.ACTIVITIES)).isEqualByComparingTo("200.00"); // 20*2*5
		assertThat(t.byCategory().get(BudgetCategory.MISCELLANEOUS)).isEqualByComparingTo("88.00"); // 5% of 1760
		assertThat(t.byCategory().get(BudgetCategory.EMERGENCY_RESERVE)).isEqualByComparingTo("184.80"); // 10% of 1848
		assertThat(t.total()).isEqualByComparingTo("2032.80");
	}

	@Test
	void tiersAreStrictlyOrderedAndScaleByTheirMultiplier() {
		BudgetEstimate e = calculator.calculate(request(7, 3, TravelMode.TRAIN, AccommodationTier.BUDGET, "0.15"));
		BigDecimal min = e.tiers().get(BudgetTier.MINIMUM).total();
		BigDecimal rec = e.tiers().get(BudgetTier.RECOMMENDED).total();
		BigDecimal com = e.tiers().get(BudgetTier.COMFORTABLE).total();
		BigDecimal pre = e.tiers().get(BudgetTier.PREMIUM).total();

		assertThat(min).isLessThan(rec);
		assertThat(rec).isLessThan(com);
		assertThat(com).isLessThan(pre);
		// Multipliers are 0.70 / 1.00 / 1.35 / 1.90, so totals agree up to per-category rounding.
		assertThat(min).isCloseTo(rec.multiply(new BigDecimal("0.70")), org.assertj.core.data.Offset.offset(new BigDecimal("0.10")));
		assertThat(pre).isCloseTo(rec.multiply(new BigDecimal("1.90")), org.assertj.core.data.Offset.offset(new BigDecimal("0.10")));
	}

	@Test
	void travelModeAndAccommodationChangeTheirOwnCategories() {
		BudgetEstimate flight = calculator.calculate(request(4, 2, TravelMode.FLIGHT, AccommodationTier.LUXURY, "0.10"));
		BudgetEstimate car = calculator.calculate(request(4, 2, TravelMode.CAR, AccommodationTier.HOSTEL, "0.10"));
		TierBreakdown f = flight.tiers().get(BudgetTier.RECOMMENDED);
		TierBreakdown c = car.tiers().get(BudgetTier.RECOMMENDED);

		assertThat(f.byCategory().get(BudgetCategory.TRANSPORTATION))
				.isGreaterThan(c.byCategory().get(BudgetCategory.TRANSPORTATION));
		assertThat(f.byCategory().get(BudgetCategory.ACCOMMODATION))
				.isGreaterThan(c.byCategory().get(BudgetCategory.ACCOMMODATION));
		assertThat(c.byCategory().get(BudgetCategory.LOCAL_TRANSPORTATION))
				.isLessThan(f.byCategory().get(BudgetCategory.LOCAL_TRANSPORTATION)); // own car halves local transport
		assertThat(f.byCategory().get(BudgetCategory.FOOD)).isEqualByComparingTo(c.byCategory().get(BudgetCategory.FOOD));
	}

	@Test
	void roomsRoundUpForOddTravelerCounts() {
		BudgetEstimate three = calculator.calculate(request(2, 3, TravelMode.BUS, AccommodationTier.BUDGET, "0"));
		// 3 travellers need 2 rooms: 50 * 2 * 1 night
		assertThat(three.tiers().get(BudgetTier.RECOMMENDED).byCategory().get(BudgetCategory.ACCOMMODATION))
				.isEqualByComparingTo("100.00");
	}

	@Test
	void singleDayTripHasNoAccommodationAndZeroReserveIsAllowed() {
		TierBreakdown t = calculator.calculate(request(1, 1, TravelMode.CAR, AccommodationTier.STANDARD, "0"))
				.tiers().get(BudgetTier.RECOMMENDED);

		assertThat(t.byCategory().get(BudgetCategory.ACCOMMODATION)).isEqualByComparingTo("0.00");
		assertThat(t.byCategory().get(BudgetCategory.EMERGENCY_RESERVE)).isEqualByComparingTo("0.00");
	}

	@Test
	void isDeterministic() {
		BudgetRequest r = request(6, 4, TravelMode.MIXED, AccommodationTier.STANDARD, "0.12");
		assertThat(calculator.calculate(r)).isEqualTo(calculator.calculate(r));
	}

	@Test
	void rejectsInvalidRequests() {
		assertThatThrownBy(() -> request(0, 2, TravelMode.BUS, AccommodationTier.BUDGET, "0.1"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> request(3, 0, TravelMode.BUS, AccommodationTier.BUDGET, "0.1"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> request(3, 2, TravelMode.BUS, AccommodationTier.BUDGET, "-0.1"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> request(3, 2, TravelMode.BUS, AccommodationTier.BUDGET, "1.5"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new BudgetRequest(" ", 3, 2, TravelMode.BUS, AccommodationTier.BUDGET, BigDecimal.ZERO))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void affordableTierRespectsCapZeroAndNegativeAndCurrency() {
		BudgetEstimate e = calculator.calculate(request(5, 2, TravelMode.FLIGHT, AccommodationTier.STANDARD, "0.10"));
		BigDecimal recommended = e.tiers().get(BudgetTier.RECOMMENDED).total();

		assertThat(e.highestAffordableTier(recommended, "EUR")).contains(BudgetTier.RECOMMENDED);
		assertThat(e.highestAffordableTier(new BigDecimal("100000"), "eur")).contains(BudgetTier.PREMIUM);
		assertThat(e.highestAffordableTier(BigDecimal.ZERO, "EUR")).isEmpty();
		assertThat(e.highestAffordableTier(new BigDecimal("1.00"), "EUR")).isEmpty();
		assertThatThrownBy(() -> e.highestAffordableTier(new BigDecimal("-1"), "EUR"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> e.highestAffordableTier(recommended, "USD"))
				.isInstanceOf(CurrencyMismatchException.class);
	}

	@Test
	void defaultRateCardIsCalibratedForIndianRupeesAndStaysInPlausibleRanges() {
		BudgetEstimate e = new DefaultBudgetCalculator().calculate(new BudgetRequest("INR", 4, 2, TravelMode.TRAIN,
				AccommodationTier.BUDGET, new java.math.BigDecimal("0.10")));
		BigDecimal recommended = e.tiers().get(BudgetTier.RECOMMENDED).total();
		// train 2*2,500 + stay 3 nights*2,000 + food 2*4*800 + local 2*4*300 + activities 2*4*600 = 5,000+6,000+6,400+2,400+4,800
		assertThat(e.tiers().get(BudgetTier.RECOMMENDED).byCategory().get(BudgetCategory.TRANSPORTATION))
				.isEqualByComparingTo("5000.00");
		assertThat(e.tiers().get(BudgetTier.RECOMMENDED).byCategory().get(BudgetCategory.ACCOMMODATION))
				.isEqualByComparingTo("6000.00");
		assertThat(recommended).isBetween(new BigDecimal("20000"), new BigDecimal("40000"));
		// flights cost more than trains, luxury more than a hostel, premium more than minimum
		BudgetRequest flight = new BudgetRequest("INR", 4, 2, TravelMode.FLIGHT, AccommodationTier.LUXURY, new BigDecimal("0.10"));
		BudgetRequest hostel = new BudgetRequest("INR", 4, 2, TravelMode.BUS, AccommodationTier.HOSTEL, new BigDecimal("0.10"));
		BudgetCalculator c = new DefaultBudgetCalculator();
		assertThat(c.calculate(flight).tiers().get(BudgetTier.RECOMMENDED).total())
				.isGreaterThan(c.calculate(hostel).tiers().get(BudgetTier.RECOMMENDED).total());
		assertThat(e.tiers().get(BudgetTier.PREMIUM).total()).isGreaterThan(e.tiers().get(BudgetTier.MINIMUM).total());
	}
}
