package com.travelaccountability.backend.trip;

import com.travelaccountability.backend.budget.BudgetCalculator;
import com.travelaccountability.backend.budget.BudgetCategory;
import com.travelaccountability.backend.budget.BudgetEstimate;
import com.travelaccountability.backend.budget.BudgetItem;
import com.travelaccountability.backend.budget.BudgetItemRepository;
import com.travelaccountability.backend.budget.BudgetRequest;
import com.travelaccountability.backend.common.ApiException;
import com.travelaccountability.backend.common.MoneyUtil;
import com.travelaccountability.backend.security.CurrentUser;
import com.travelaccountability.backend.trip.TripDtos.CreateTripRequest;
import com.travelaccountability.backend.trip.TripDtos.TripResponse;
import com.travelaccountability.backend.user.User;
import com.travelaccountability.backend.user.UserRepository;
import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TripService {

	static final BigDecimal DEFAULT_RESERVE_PERCENT = new BigDecimal("0.10");

	private final TripRepository trips;
	private final UserRepository users;
	private final BudgetItemRepository budgetItems;
	private final BudgetCalculator calculator;
	private final TripAccessService access;

	public TripService(TripRepository trips, UserRepository users, BudgetItemRepository budgetItems,
			BudgetCalculator calculator, TripAccessService access) {
		this.trips = trips;
		this.users = users;
		this.budgetItems = budgetItems;
		this.calculator = calculator;
		this.access = access;
	}

	@Transactional
	public TripResponse create(CreateTripRequest r) {
		if (r.endDate().isBefore(r.startDate())) {
			throw ApiException.badRequest("INVALID_DATES", "endDate must not be before startDate.");
		}
		User user = users.findById(CurrentUser.id())
				.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found."));
		Trip trip = new Trip(user, r.title().trim(), r.destinationName().trim(), r.startDate(), r.endDate(),
				r.travelerCount(), r.travelMode(), r.accommodationTier(), r.budgetTier());
		trip.setDestinationCountry(r.destinationCountry());
		if (r.totalBudgetCap() != null) {
			trip.setTotalBudgetCap(MoneyUtil.round(r.totalBudgetCap()));
		}
		if (r.currencyCode() != null) {
			trip.setCurrencyCode(r.currencyCode().toUpperCase(Locale.ROOT));
		}
		trip = trips.save(trip);

		if (Boolean.TRUE.equals(r.generateBudget())) {
			BigDecimal reserve = r.reservePercent() == null ? DEFAULT_RESERVE_PERCENT : r.reservePercent();
			BudgetEstimate estimate = calculator.calculate(new BudgetRequest(trip.getCurrencyCode(),
					durationDays(trip), trip.getTravelerCount(), trip.getTravelMode(), trip.getAccommodationTier(),
					reserve));
			var breakdown = estimate.tiers().get(trip.getBudgetTier());
			for (BudgetCategory category : BudgetCategory.values()) {
				BudgetItem item = new BudgetItem(trip, category, breakdown.byCategory().get(category));
				item.setNotes("Generated from the " + trip.getBudgetTier() + " estimate");
				budgetItems.save(item);
			}
		}
		return TripResponse.of(trip);
	}

	@Transactional(readOnly = true)
	public List<TripResponse> list() {
		return trips.findByUserId(CurrentUser.id()).stream()
				.sorted(Comparator.comparing(Trip::getStartDate).thenComparing(Trip::getId))
				.map(TripResponse::of).toList();
	}

	@Transactional(readOnly = true)
	public TripResponse get(long tripId) {
		return TripResponse.of(access.requireOwned(tripId));
	}

	@Transactional
	public TripResponse updateStatus(long tripId, TripStatus status) {
		Trip trip = access.requireOwned(tripId);
		boolean terminal = trip.getStatus() == TripStatus.COMPLETED || trip.getStatus() == TripStatus.CANCELLED;
		if (terminal && status != trip.getStatus()) {
			throw ApiException.conflict("INVALID_STATUS_TRANSITION",
					"A " + trip.getStatus() + " trip cannot change status.");
		}
		trip.setStatus(status);
		return TripResponse.of(trips.save(trip));
	}

	public static int durationDays(Trip trip) {
		return (int) ChronoUnit.DAYS.between(trip.getStartDate(), trip.getEndDate()) + 1;
	}
}
