package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.accountability.ReadinessReport.ReadinessBand;
import com.travelaccountability.backend.common.MoneyUtil;
import com.travelaccountability.backend.task.TaskNode;
import java.util.List;

/**
 * Baseline B1: a plain checklist. Score is the percentage of all tasks completed or skipped; the
 * trip is flagged at risk when that percentage is below {@code riskBelowPercent}. It knows nothing
 * about deadlines, dependencies, lead times or money. Evaluation-only.
 */
public final class ChecklistBaseline implements ReadinessStrategy {

	private final double riskBelowPercent;

	public ChecklistBaseline(double riskBelowPercent) {
		this.riskBelowPercent = riskBelowPercent;
	}

	@Override
	public String name() {
		return "B1-Checklist";
	}

	@Override
	public ReadinessReport assess(ReadinessInput input) {
		List<TaskNode> tasks = input.tasks();
		long done = tasks.stream().filter(TaskNode::resolved).count();
		double pct = tasks.isEmpty() ? 100.0 : 100.0 * done / tasks.size();
		double score = Math.round(pct * 10.0) / 10.0;
		return new ReadinessReport(name(), score, ReadinessBand.of(score), score < riskBelowPercent, List.of(),
				List.of(), List.of(), MoneyUtil.ZERO, false);
	}
}
