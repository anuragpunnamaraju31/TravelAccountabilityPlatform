package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.task.TaskPriority;
import java.util.EnumMap;
import java.util.Map;

/**
 * Tunable constants of the DTRR readiness score. The defaults are initial design choices, NOT
 * empirically fitted values; calibrating them is future research work (to be determined).
 *
 * @param slackHorizonDays      float at or above which a task counts as having full slack
 * @param criticalFloatDays     tasks with float at or below this are treated as on the critical path
 * @param infeasibleScoreCap    score ceiling while any mandatory task cannot meet its deadline
 * @param shortfallScoreCap     score ceiling while remaining task costs are not fully funded
 */
public record DtrrParameters(double completionWeight, double criticalPathWeight, double slackWeight,
		double budgetWeight, Map<TaskPriority, Integer> priorityWeights, int slackHorizonDays, int criticalFloatDays,
		double infeasibleScoreCap, double shortfallScoreCap) {

	public DtrrParameters {
		double sum = completionWeight + criticalPathWeight + slackWeight + budgetWeight;
		if (Math.abs(sum - 1.0) > 1e-9) {
			throw new IllegalArgumentException("factor weights must sum to 1.0 but sum to " + sum);
		}
		if (slackHorizonDays < 1) {
			throw new IllegalArgumentException("slackHorizonDays must be at least 1");
		}
	}

	public static DtrrParameters defaults() {
		Map<TaskPriority, Integer> w = new EnumMap<>(TaskPriority.class);
		w.put(TaskPriority.LOW, 1);
		w.put(TaskPriority.MEDIUM, 2);
		w.put(TaskPriority.HIGH, 3);
		w.put(TaskPriority.CRITICAL, 4);
		return new DtrrParameters(0.30, 0.30, 0.25, 0.15, w, 7, 3, 49.0, 79.0);
	}
}
