package com.travelaccountability.backend.budget;

import com.travelaccountability.backend.trip.AccommodationTier;
import com.travelaccountability.backend.trip.TravelMode;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * Unit rates the calculator multiplies by. {@link #defaults()} is an Indian-domestic rate card in INR.
 *
 * <p>TRANSPARENCY: these are rounded, hand-set planning assumptions informed by typical Indian domestic
 * travel costs. They are NOT live prices and were NOT sourced from a fare/price feed (to be determined).
 * Real costs vary widely by season, route and booking date; users should treat estimates as a starting
 * point and edit the generated budget lines. {@link #notional()} keeps the original unit-less values so
 * the engine's arithmetic tests stay independent of any currency calibration.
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

	/**
	 * INR rate card (per traveller / per day unless stated).
	 * <ul>
	 * <li>Round-trip intercity transport per traveller: FLIGHT 9,000 (economy, booked 2-4 weeks ahead),
	 * TRAIN 2,500 (mix of Sleeper/3AC on a 1,000-1,500 km route), BUS 2,000 (AC sleeper/seater),
	 * CAR 3,000 (fuel, tolls and driver/rental share per traveller), MIXED 5,000.</li>
	 * <li>Accommodation, per room per night (a room sleeps 2): HOSTEL 1,200 (two dorm beds),
	 * BUDGET 2,000, STANDARD 4,000 (3-star), LUXURY 10,000.</li>
	 * <li>Food 800, local transport 300 (auto/cab/taxi share), activities and entry fees 600.</li>
	 * <li>Tier multipliers scale the whole estimate: MINIMUM 0.70, RECOMMENDED 1.00, COMFORTABLE 1.35, PREMIUM 1.90.</li>
	 * </ul>
	 */
	public static BudgetRateCard defaults() {
		Map<TravelMode, BigDecimal> transport = new EnumMap<>(TravelMode.class);
		transport.put(TravelMode.FLIGHT, bd("9000"));
		transport.put(TravelMode.TRAIN, bd("2500"));
		transport.put(TravelMode.BUS, bd("2000"));
		transport.put(TravelMode.CAR, bd("3000"));
		transport.put(TravelMode.MIXED, bd("5000"));

		Map<TravelMode, BigDecimal> local = new EnumMap<>(TravelMode.class);
		local.put(TravelMode.FLIGHT, bd("1.0"));
		local.put(TravelMode.TRAIN, bd("1.0"));
		local.put(TravelMode.BUS, bd("1.0"));
		local.put(TravelMode.CAR, bd("0.5"));
		local.put(TravelMode.MIXED, bd("1.0"));

		Map<AccommodationTier, BigDecimal> rooms = new EnumMap<>(AccommodationTier.class);
		rooms.put(AccommodationTier.HOSTEL, bd("1200"));
		rooms.put(AccommodationTier.BUDGET, bd("2000"));
		rooms.put(AccommodationTier.STANDARD, bd("4000"));
		rooms.put(AccommodationTier.LUXURY, bd("10000"));

		return build(transport, local, rooms, bd("800"), bd("300"), bd("600"));
	}

	/** The original placeholder rates in one notional currency; used by arithmetic unit tests. */
	public static BudgetRateCard notional() {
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

		return build(transport, local, rooms, bd("30"), bd("10"), bd("20"));
	}

	private static BudgetRateCard build(Map<TravelMode, BigDecimal> transport, Map<TravelMode, BigDecimal> local,
			Map<AccommodationTier, BigDecimal> rooms, BigDecimal food, BigDecimal localPerDay, BigDecimal activities) {
		Map<BudgetTier, BigDecimal> tiers = new EnumMap<>(BudgetTier.class);
		tiers.put(BudgetTier.MINIMUM, bd("0.70"));
		tiers.put(BudgetTier.RECOMMENDED, bd("1.00"));
		tiers.put(BudgetTier.COMFORTABLE, bd("1.35"));
		tiers.put(BudgetTier.PREMIUM, bd("1.90"));
		return new BudgetRateCard(transport, local, rooms, food, localPerDay, activities, bd("0.05"), tiers, 2);
	}

	private static BigDecimal bd(String value) {
		return new BigDecimal(value);
	}
}
