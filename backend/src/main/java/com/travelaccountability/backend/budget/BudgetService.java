package com.travelaccountability.backend.budget;

import com.travelaccountability.backend.accountability.BudgetPosition;
import com.travelaccountability.backend.budget.BudgetDtos.BudgetSummaryResponse;
import com.travelaccountability.backend.budget.BudgetDtos.CreateItemRequest;
import com.travelaccountability.backend.budget.BudgetDtos.EstimateRequest;
import com.travelaccountability.backend.budget.BudgetDtos.EstimateResponse;
import com.travelaccountability.backend.budget.BudgetDtos.ItemResponse;
import com.travelaccountability.backend.budget.BudgetDtos.UpdateItemRequest;
import com.travelaccountability.backend.common.ApiException;
import com.travelaccountability.backend.common.MoneyUtil;
import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.trip.TripAccessService;
import com.travelaccountability.backend.trip.TripService;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BudgetService {

	private final TripAccessService access;
	private final BudgetItemRepository items;
	private final BudgetCalculator calculator;

	public BudgetService(TripAccessService access, BudgetItemRepository items, BudgetCalculator calculator) {
		this.access = access;
		this.items = items;
		this.calculator = calculator;
	}

	/** Stateless preview: nothing is persisted. */
	@Transactional(readOnly = true)
	public EstimateResponse estimate(long tripId, EstimateRequest request) {
		Trip trip = access.requireOwned(tripId);
		BigDecimal reserve = request == null || request.reservePercent() == null
				? new BigDecimal("0.10") : request.reservePercent();
		BudgetEstimate estimate = calculator.calculate(new BudgetRequest(trip.getCurrencyCode(),
				TripService.durationDays(trip), trip.getTravelerCount(), trip.getTravelMode(),
				trip.getAccommodationTier(), reserve));
		BudgetTier affordable = trip.getTotalBudgetCap() == null ? null
				: estimate.highestAffordableTier(trip.getTotalBudgetCap(), trip.getCurrencyCode()).orElse(null);
		return new EstimateResponse(estimate, trip.getBudgetTier(), affordable);
	}

	/** Same engine as {@link #estimate}, for a trip that does not exist yet. Persists nothing. */
	public EstimateResponse preview(BudgetDtos.PreviewRequest r) {
		if (r.endDate().isBefore(r.startDate())) {
			throw ApiException.badRequest("INVALID_DATES", "endDate must not be before startDate.");
		}
		String currency = r.currencyCode() == null ? "INR" : r.currencyCode().toUpperCase(java.util.Locale.ROOT);
		BigDecimal reserve = r.reservePercent() == null ? new BigDecimal("0.10") : r.reservePercent();
		int days = (int) java.time.temporal.ChronoUnit.DAYS.between(r.startDate(), r.endDate()) + 1;
		BudgetEstimate estimate = calculator.calculate(new BudgetRequest(currency, days, r.travelerCount(),
				r.travelMode(), r.accommodationTier(), reserve));
		BudgetTier affordable = r.totalBudgetCap() == null ? null
				: estimate.highestAffordableTier(r.totalBudgetCap(), currency).orElse(null);
		return new EstimateResponse(estimate, null, affordable);
	}

	@Transactional(readOnly = true)
	public BudgetSummaryResponse summary(long tripId) {
		Trip trip = access.requireOwned(tripId);
		List<BudgetItem> all = sorted(items.findByTripId(trip.getId()));
		BigDecimal planned = sum(all, BudgetItem::getPlannedAmount);
		BigDecimal actual = sum(all, BudgetItem::getActualAmount);
		List<BudgetItem> reserve = all.stream().filter(i -> i.getCategory() == BudgetCategory.EMERGENCY_RESERVE).toList();
		BigDecimal reservePlanned = sum(reserve, BudgetItem::getPlannedAmount);
		BigDecimal reserveActual = sum(reserve, BudgetItem::getActualAmount);
		BigDecimal cap = trip.getTotalBudgetCap();
		return new BudgetSummaryResponse(trip.getCurrencyCode(), cap, all.stream().map(ItemResponse::of).toList(),
				planned, actual, reservePlanned, reserveActual, reserveRemaining(all),
				cap == null ? null : cap.subtract(actual), cap != null && planned.compareTo(cap) > 0);
	}

	@Transactional
	public ItemResponse addItem(long tripId, CreateItemRequest r) {
		Trip trip = access.requireOwned(tripId);
		BudgetItem item = new BudgetItem(trip, r.category(), MoneyUtil.round(r.plannedAmount()));
		if (r.actualAmount() != null) {
			item.setActualAmount(MoneyUtil.round(r.actualAmount()));
		}
		item.setNotes(r.notes());
		return ItemResponse.of(items.save(item));
	}

	@Transactional
	public ItemResponse updateItem(long tripId, long itemId, UpdateItemRequest r) {
		Trip trip = access.requireOwned(tripId);
		BudgetItem item = items.findByIdAndTripId(itemId, trip.getId())
				.orElseThrow(() -> ApiException.notFound("BUDGET_ITEM_NOT_FOUND", "Budget item not found."));
		if (r.plannedAmount() != null) {
			item.setPlannedAmount(MoneyUtil.round(r.plannedAmount()));
		}
		if (r.actualAmount() != null) {
			item.setActualAmount(MoneyUtil.round(r.actualAmount()));
		}
		if (r.notes() != null) {
			item.setNotes(r.notes());
		}
		return ItemResponse.of(items.save(item));
	}

	/** Money position used by the readiness and recovery engines. */
	@Transactional(readOnly = true)
	public BudgetPosition position(Trip trip) {
		List<BudgetItem> all = items.findByTripId(trip.getId());
		return new BudgetPosition(trip.getCurrencyCode(), trip.getTotalBudgetCap(),
				sum(all, BudgetItem::getActualAmount), reserveRemaining(all));
	}

	/**
	 * Moves {@code amount} out of the emergency reserve by lowering its planned amount (never below what
	 * was already spent). Called only after the traveller confirms a recovery action.
	 */
	@Transactional
	public void drawFromReserve(Trip trip, BigDecimal amount) {
		List<BudgetItem> reserve = sorted(items.findByTripId(trip.getId())).stream()
				.filter(i -> i.getCategory() == BudgetCategory.EMERGENCY_RESERVE).toList();
		BigDecimal remaining = reserveRemaining(reserve);
		if (amount.compareTo(remaining) > 0) {
			throw ApiException.conflict("INSUFFICIENT_RESERVE", "The emergency reserve no longer covers this action.");
		}
		BigDecimal left = amount;
		for (BudgetItem item : reserve) {
			BigDecimal reducible = MoneyUtil.max(item.getPlannedAmount().subtract(item.getActualAmount()), MoneyUtil.ZERO);
			BigDecimal take = MoneyUtil.min(left, reducible);
			if (take.signum() > 0) {
				item.setPlannedAmount(MoneyUtil.round(item.getPlannedAmount().subtract(take)));
				items.save(item);
				left = left.subtract(take);
			}
		}
	}

	private static BigDecimal reserveRemaining(List<BudgetItem> all) {
		return all.stream().filter(i -> i.getCategory() == BudgetCategory.EMERGENCY_RESERVE)
				.map(i -> MoneyUtil.max(i.getPlannedAmount().subtract(i.getActualAmount()), MoneyUtil.ZERO))
				.reduce(MoneyUtil.ZERO, BigDecimal::add);
	}

	private static BigDecimal sum(List<BudgetItem> list, java.util.function.Function<BudgetItem, BigDecimal> f) {
		return list.stream().map(f).reduce(MoneyUtil.ZERO, BigDecimal::add);
	}

	private static List<BudgetItem> sorted(List<BudgetItem> list) {
		return list.stream().sorted(Comparator.comparing(BudgetItem::getId)).toList();
	}
}
