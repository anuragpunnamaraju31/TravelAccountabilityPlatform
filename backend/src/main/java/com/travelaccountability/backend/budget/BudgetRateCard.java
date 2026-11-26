package com.travelaccountability.backend.budget;

import com.travelaccountability.backend.trip.AccommodationTier;
import com.travelaccountability.backend.trip.TravelMode;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * Unit rates the calculator multiplies by. The defaults are PLACEHOLDER ASSUMPTIONS in one
 * notional currency, chosen to make the engine deterministic and testable. They are not
 * calibrated against real prices (to be determined) and must be replaced by sourced data.
 */
public record BudgetRateCard(
		Map<TravelMode, BigDecimal> roundTripTransportPerTraveler,
		Map<TravelMode, BigDecimal> localTransportFactor,
		Map<AccommodationTier, BigDecimal> nightlyRatePerRoom,
		BigDecimal foodPerPersonDay,
		BigDecimal localTransportPerPersonDay,
		BigDecimal activitiesPerPersonDay,
		BigDecimal miscellaneousRate,
		Map<BudgetTier, BigDecimal> tierMultiplier,
		int travelersPerRoom) {

	public static BudgetRateCard defaults() {
		Map<TravelMode, BigDecimal> transport = new EnumMap<>(TravelMode.class);
		transport.put(TravelMode.FLIGHT, bd("400"));
		transport.put(TravelMode.TRAIN, bd("120"));
		transport.put(TravelMode.BUS, bd("60"));
		transport.put(TravelMode.CAR, bd("90"));
		transport.put(TravelMode.MIXED, bd("200"));

		Map<TravelMode, BigDecimal> local = new EnumMap<>(TravelMode.class);
		local.put(TravelMode.FLIGHT, bd("1.0"));
		local.put(TravelMode.TRAIN, bd("1.0"));
		local.put(TravelMode.BUS, bd("1.0"));
		local.put(TravelMode.CAR, bd("0.5"));
		local.put(TravelMode.MIXED, bd("1.0"));

		Map<AccommodationTier, BigDecimal> rooms = new EnumMap<>(AccommodationTier.class);
		rooms.put(AccommodationTier.HOSTEL, bd("25"));
		rooms.put(AccommodationTier.BUDGET, bd("50"));
		rooms.put(AccommodationTier.STANDARD, bd("90"));
		rooms.put(AccommodationTier.LUXURY, bd("220"));

		Map<BudgetTier, BigDecimal> tiers = new EnumMap<>(BudgetTier.class);
		tiers.put(BudgetTier.MINIMUM, bd("0.70"));
		tiers.put(BudgetTier.RECOMMENDED, bd("1.00"));
		tiers.put(BudgetTier.COMFORTABLE, bd("1.35"));
		tiers.put(BudgetTier.PREMIUM, bd("1.90"));

		return new BudgetRateCard(transport, local, rooms, bd("30"), bd("10"), bd("20"), bd("0.05"), tiers, 2);
	}

	private static BigDecimal bd(String value) {
		return new BigDecimal(value);
	}
}
