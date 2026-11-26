package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.accountability.ReadinessReport.ReadinessBand;
import com.travelaccountability.backend.common.MoneyUtil;
import com.travelaccountability.backend.task.TaskNode;
import java.util.List;

/**
 * Baseline B2: deadline-only risk check. The trip is at risk exactly when some unresolved mandatory
 * task is already past its deadline; the score is the share of mandatory tasks not overdue.
 * It ignores dependencies, lead times and money. Evaluation-only.
 */
public final class DeadlineOnlyBaseline implements ReadinessStrategy {

	@Override
	public String name() {
		return "B2-DeadlineOnly";
	}

	@Override
	public ReadinessReport assess(ReadinessInput input) {
		List<TaskNode> mandatory = input.tasks().stream().filter(TaskNode::mandatory).toList();
		long overdue = mandatory.stream()
				.filter(t -> !t.resolved() && t.deadline().isBefore(input.today())).count();
		double pct = mandatory.isEmpty() ? 100.0 : 100.0 * (mandatory.size() - overdue) / mandatory.size();
		double score = Math.round(pct * 10.0) / 10.0;
		return new ReadinessReport(name(), score, ReadinessBand.of(score), overdue > 0, List.of(), List.of(),
				List.of(), MoneyUtil.ZERO, false);
	}
}
