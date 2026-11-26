package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.accountability.AccountabilityDtos.ApplyRecoveryRequest;
import com.travelaccountability.backend.accountability.AccountabilityDtos.ApplyRecoveryResponse;
import com.travelaccountability.backend.accountability.AccountabilityDtos.ReadinessResponse;
import com.travelaccountability.backend.accountability.AccountabilityDtos.RecoveryResponse;
import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryAction;
import com.travelaccountability.backend.budget.BudgetService;
import com.travelaccountability.backend.common.ApiException;
import com.travelaccountability.backend.task.Task;
import com.travelaccountability.backend.task.TaskService;
import com.travelaccountability.backend.task.TaskStatus;
import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.trip.TripAccessService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates the deterministic engines on live data. It never lets anything but the traveller's
 * explicit confirmation change tasks or money, and it only applies actions the planner itself
 * currently judges feasible.
 */
@Service
public class AccountabilityService {

	private final TripAccessService access;
	private final TaskService tasks;
	private final BudgetService budget;
	private final ReadinessStrategy readiness;
	private final RecoveryPlanner planner;
	private final Clock clock;

	public AccountabilityService(TripAccessService access, TaskService tasks, BudgetService budget,
			ReadinessStrategy readiness, RecoveryPlanner planner, Clock clock) {
		this.access = access;
		this.tasks = tasks;
		this.budget = budget;
		this.readiness = readiness;
		this.planner = planner;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public ReadinessResponse readiness(long tripId) {
		return respond(access.requireOwned(tripId));
	}

	@Transactional(readOnly = true)
	public RecoveryResponse recovery(long tripId) {
		Trip trip = access.requireOwned(tripId);
		return new RecoveryResponse(trip.getId(), LocalDate.now(clock), planner.plan(input(trip)));
	}

	@Transactional
	public ApplyRecoveryResponse apply(long tripId, ApplyRecoveryRequest request) {
		if (!Boolean.TRUE.equals(request.confirmed())) {
			throw ApiException.badRequest("CONFIRMATION_REQUIRED",
					"Recovery actions are suggestions; set confirmed=true to apply one.");
		}
		Trip trip = access.requireOwned(tripId);
		RecoveryAction action = planner.plan(input(trip)).feasible().stream()
				.filter(a -> a.type() == request.type() && Objects.equals(a.taskId(), request.taskId()))
				.findFirst()
				.orElseThrow(() -> ApiException.conflict("RECOVERY_ACTION_NOT_AVAILABLE",
						"That action is not currently a feasible recovery action for this trip."));

		switch (action.type()) {
			case DROP_OPTIONAL_TASK -> {
				Task task = tasks.requireTask(trip.getId(), action.taskId());
				task.setStatus(TaskStatus.SKIPPED);
				task.setCompletedAt(null);
				tasks.save(task);
			}
			case RESCHEDULE_DEPENDENT -> {
				Task task = tasks.requireTask(trip.getId(), action.taskId());
				task.setDeadline(action.newDeadline());
				tasks.save(task);
			}
			case EXPEDITE_PREREQUISITE -> {
				Task task = tasks.requireTask(trip.getId(), action.taskId());
				budget.drawFromReserve(trip, action.reserveCost());
				task.setEstimatedLeadDays(Math.max(0, task.getEstimatedLeadDays() - action.leadDaysSaved()));
				task.setEstimatedCost(task.getEstimatedCost().add(action.reserveCost()));
				tasks.save(task);
			}
			case REALLOCATE_RESERVE_BUDGET -> budget.drawFromReserve(trip, action.reserveCost());
		}
		return new ApplyRecoveryResponse(action, respond(trip));
	}

	/** Used by the alert dispatcher; same data and engine as the readiness endpoint. */
	@Transactional(readOnly = true)
	public ReadinessReport assess(Trip trip) {
		return readiness.assess(input(trip));
	}

	private ReadinessResponse respond(Trip trip) {
		LocalDate today = LocalDate.now(clock);
		ReadinessReport report = readiness.assess(input(trip));
		return new ReadinessResponse(trip.getId(), today, trip.getStartDate(),
				ChronoUnit.DAYS.between(today, trip.getStartDate()), report);
	}

	private ReadinessInput input(Trip trip) {
		return new ReadinessInput(LocalDate.now(clock), trip.getStartDate(), tasks.nodes(trip.getId()),
				tasks.edges(trip.getId()), budget.position(trip));
	}
}
