package com.travelaccountability.backend.integration;

import com.travelaccountability.backend.accountability.AccountabilityDtos.ReadinessResponse;
import com.travelaccountability.backend.accountability.AccountabilityDtos.RecoveryResponse;
import com.travelaccountability.backend.accountability.AccountabilityService;
import com.travelaccountability.backend.accountability.ReadinessReport;
import com.travelaccountability.backend.accountability.ReadinessReport.TaskAssessment;
import com.travelaccountability.backend.integration.AiDtos.AnswerResult;
import com.travelaccountability.backend.integration.AiDtos.ExplanationResult;
import com.travelaccountability.backend.integration.AiDtos.ReadinessExplanationResponse;
import com.travelaccountability.backend.integration.AiDtos.ReadinessSnapshot;
import com.travelaccountability.backend.integration.AiDtos.RecommendationResult;
import com.travelaccountability.backend.integration.AiDtos.SnapshotAction;
import com.travelaccountability.backend.integration.AiDtos.SnapshotFactor;
import com.travelaccountability.backend.integration.AiDtos.SnapshotTask;
import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.trip.TripAccessService;
import com.travelaccountability.backend.user.UserService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Orchestrates AI features. Deliberately not transactional: no database transaction is held open
 * while waiting for the AI service, and nothing returned by the AI is ever persisted.
 */
@Service
public class AiService {

	private static final Logger log = LoggerFactory.getLogger(AiService.class);

	private final AiServiceClient client;
	private final UserService users;
	private final TripAccessService access;
	private final AccountabilityService accountability;

	public AiService(AiServiceClient client, UserService users, TripAccessService access,
			AccountabilityService accountability) {
		this.client = client;
		this.users = users;
		this.access = access;
		this.accountability = accountability;
	}

	/** Throws {@link AiServiceUnavailableException} (HTTP 503) when the AI service is down. */
	public RecommendationResult recommend(String query) {
		return client.recommend(query.strip(), users.me().travelPreferences());
	}

	public AnswerResult ask(String question) {
		return client.ask(question.strip());
	}

	/**
	 * The report is computed deterministically first (and ownership checked); the AI only narrates it.
	 * If the AI is unavailable a template explanation built from the same report is returned instead.
	 */
	public ReadinessExplanationResponse explainReadiness(long tripId) {
		Trip trip = access.requireOwned(tripId);
		ReadinessResponse readiness = accountability.readiness(tripId);
		RecoveryResponse recovery = accountability.recovery(tripId);
		ReadinessReport report = readiness.report();
		ReadinessSnapshot snapshot = snapshot(trip, readiness, recovery);

		try {
			ExplanationResult ai = client.explainReadiness(snapshot);
			return response(tripId, report, ai.explanation(), ai.keyRisks(), ai.nextSteps(), "AI_SERVICE",
					ai.generatedBy(), true);
		}
		catch (AiServiceUnavailableException e) {
			log.info("Readiness explanation for trip {} served from the deterministic fallback", tripId);
			List<String> risks = risks(snapshot);
			return response(tripId, report, summary(snapshot), risks, steps(snapshot), "DETERMINISTIC_FALLBACK",
					"deterministic-template", false);
		}
	}

	// ------------------------------------------------------------------ snapshot + fallback

	static ReadinessSnapshot snapshot(Trip trip, ReadinessResponse readiness, RecoveryResponse recovery) {
		ReadinessReport r = readiness.report();
		List<SnapshotFactor> factors = r.factors().stream().limit(12)
				.map(f -> new SnapshotFactor(cut(f.name(), 100), f.value() * 100.0, f.weight())).toList();
		List<SnapshotTask> tasks = r.criticalIncompleteTasks().stream().limit(20)
				.map(a -> new SnapshotTask(cut(a.title(), 200), a.effectiveStatus().name(), reason(a))).toList();
		List<SnapshotAction> actions = recovery.plan().feasible().stream().limit(10)
				.map(a -> new SnapshotAction(a.type().name(), cut(a.description(), 300))).toList();
		BigDecimal shortfall = r.budgetShortfall();
		return new ReadinessSnapshot(r.score(), r.band().name(), r.atRisk(), readiness.daysToDeparture(),
				shortfall, trip.getCurrencyCode(), factors, tasks, actions);
	}

	private static String reason(TaskAssessment a) {
		if (a.overdue()) {
			return "deadline already passed";
		}
		if (a.infeasible()) {
			return "can no longer meet its deadline (float " + a.floatDays() + " days)";
		}
		return a.blocksDownstream() ? "blocks other tasks" : "on the critical path";
	}

	static String summary(ReadinessSnapshot s) {
		StringBuilder text = new StringBuilder(String.format("Your readiness score is %.0f/100 (%s).", s.score(),
				s.band().replace('_', ' ').toLowerCase()));
		if (s.daysToDeparture() != null) {
			text.append(" There are ").append(s.daysToDeparture()).append(" day(s) until departure.");
		}
		text.append(s.atRisk() ? " The trip is currently at risk because of the items below."
				: " Nothing currently threatens the departure date.");
		return text.toString();
	}

	static List<String> risks(ReadinessSnapshot s) {
		List<String> risks = new ArrayList<>();
		s.criticalTasks().stream().limit(5)
				.forEach(t -> risks.add(t.title() + " [" + t.status() + "]: " + t.reason()));
		if (s.budgetShortfall() != null && s.budgetShortfall().signum() > 0) {
			risks.add("Budget shortfall of " + s.budgetShortfall().toPlainString() + " " + s.currencyCode()
					+ " against remaining task costs");
		}
		return risks;
	}

	static List<String> steps(ReadinessSnapshot s) {
		List<String> steps = new ArrayList<>(s.recoveryActions().stream().limit(3)
				.map(SnapshotAction::description).toList());
		if (steps.isEmpty() && !s.criticalTasks().isEmpty()) {
			steps.add("Start with '" + s.criticalTasks().get(0).title() + "' - it is the most urgent open item.");
		}
		if (steps.isEmpty()) {
			steps.add("Keep completing tasks in order; nothing critical needs recovery right now.");
		}
		return steps;
	}

	private static ReadinessExplanationResponse response(long tripId, ReadinessReport report, String explanation,
			List<String> risks, List<String> steps, String source, String generatedBy, boolean aiAvailable) {
		return new ReadinessExplanationResponse(tripId, report.score(), report.band().name(), report.atRisk(),
				explanation, risks, steps, source, generatedBy, aiAvailable);
	}

	private static String cut(String text, int max) {
		return text == null || text.length() <= max ? text : text.substring(0, max);
	}
}
