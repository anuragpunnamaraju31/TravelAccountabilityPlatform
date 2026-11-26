package com.travelaccountability.backend.budget;

import static com.travelaccountability.backend.common.MoneyUtil.round;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Rate-card based estimate. For each tier (multiplier m):
 * <pre>
 *   TRANSPORTATION       = transportPerTraveler[mode] * travelers * m
 *   ACCOMMODATION        = roomRate[tier] * ceil(travelers / perRoom) * nights * m   (nights = days - 1)
 *   FOOD                 = foodPerPersonDay * travelers * days * m
 *   LOCAL_TRANSPORTATION = localPerPersonDay * localFactor[mode] * travelers * days * m
 *   ACTIVITIES           = activitiesPerPersonDay * travelers * days * m
 *   MISCELLANEOUS        = miscRate * (sum of the five above)
 *   EMERGENCY_RESERVE    = reservePercent * (sum of the five above + MISCELLANEOUS)
 * </pre>
 * Every category is rounded to 2 dp first and the total is the sum of the rounded categories.
 */
@Service
public class DefaultBudgetCalculator implements BudgetCalculator {

	private final BudgetRateCard rates;

	public DefaultBudgetCalculator() {
		this(BudgetRateCard.defaults());
	}

	public DefaultBudgetCalculator(BudgetRateCard rates) {
		this.rates = rates;
	}

	@Override
	public BudgetEstimate calculate(BudgetRequest request) {
		Map<BudgetTier, BudgetEstimate.TierBreakdown> tiers = new EnumMap<>(BudgetTier.class);
		for (BudgetTier tier : BudgetTier.values()) {
			tiers.put(tier, breakdown(request, tier));
		}
		return new BudgetEstimate(request.currencyCode(), tiers);
	}

	private BudgetEstimate.TierBreakdown breakdown(BudgetRequest r, BudgetTier tier) {
		BigDecimal m = rates.tierMultiplier().get(tier);
		BigDecimal travelers = BigDecimal.valueOf(r.travelerCount());
		BigDecimal days = BigDecimal.valueOf(r.durationDays());
		BigDecimal nights = BigDecimal.valueOf(r.durationDays() - 1L);
		BigDecimal rooms = BigDecimal.valueOf(Math.ceilDiv(r.travelerCount(), rates.travelersPerRoom()));

		Map<BudgetCategory, BigDecimal> amounts = new EnumMap<>(BudgetCategory.class);
		amounts.put(BudgetCategory.TRANSPORTATION,
				round(rates.roundTripTransportPerTraveler().get(r.travelMode()).multiply(travelers).multiply(m)));
		amounts.put(BudgetCategory.ACCOMMODATION,
				round(rates.nightlyRatePerRoom().get(r.accommodationTier()).multiply(rooms).multiply(nights).multiply(m)));
		amounts.put(BudgetCategory.FOOD, round(rates.foodPerPersonDay().multiply(travelers).multiply(days).multiply(m)));
		amounts.put(BudgetCategory.LOCAL_TRANSPORTATION,
				round(rates.localTransportPerPersonDay().multiply(rates.localTransportFactor().get(r.travelMode()))
						.multiply(travelers).multiply(days).multiply(m)));
		amounts.put(BudgetCategory.ACTIVITIES,
				round(rates.activitiesPerPersonDay().multiply(travelers).multiply(days).multiply(m)));

		BigDecimal subtotal = amounts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal misc = round(subtotal.multiply(rates.miscellaneousRate()));
		amounts.put(BudgetCategory.MISCELLANEOUS, misc);
		amounts.put(BudgetCategory.EMERGENCY_RESERVE, round(subtotal.add(misc).multiply(r.reservePercent())));

		BigDecimal total = amounts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
		return new BudgetEstimate.TierBreakdown(tier, amounts, round(total));
	}
}
