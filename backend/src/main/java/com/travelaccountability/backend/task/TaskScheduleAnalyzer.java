package com.travelaccountability.backend.task;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Lead-time- and dependency-aware schedule analysis (forward/backward pass of the critical path
 * method). It detects "silent" infeasibility: a task whose deadline has not passed yet but can no
 * longer be met because its lead time, or the lead time of its prerequisites, does not fit.
 *
 * <p>Simplifications (documented limits): lead time is not reduced for tasks already in progress,
 * and the traveller is assumed able to work on independent tasks in parallel.
 */
@Service
public class TaskScheduleAnalyzer {

	/** Schedules for all unresolved tasks; resolved tasks do not appear in the result. */
	public Map<Long, TaskSchedule> analyze(TaskGraph graph, LocalDate today, LocalDate departure) {
		Map<Long, LocalDate> earliestStart = new HashMap<>();
		Map<Long, LocalDate> earliestFinish = new HashMap<>();

		for (long id : graph.order()) {
			TaskNode task = graph.node(id);
			if (task.resolved()) {
				continue;
			}
			LocalDate start = today;
			for (long p : graph.constrainingPrerequisites(id)) {
				start = later(start, earliestFinish.get(p));
			}
			earliestStart.put(id, start);
			earliestFinish.put(id, start.plusDays(task.estimatedLeadDays()));
		}

		Map<Long, LocalDate> latestFinish = new HashMap<>();
		List<Long> order = graph.order();
		for (int i = order.size() - 1; i >= 0; i--) {
			long id = order.get(i);
			TaskNode task = graph.node(id);
			if (task.resolved()) {
				continue;
			}
			LocalDate limit = task.deadline().isBefore(departure) ? task.deadline() : departure;
			for (long d : graph.constrainedDependents(id)) {
				LocalDate dependentLatestStart = latestFinish.get(d).minusDays(graph.node(d).estimatedLeadDays());
				if (dependentLatestStart.isBefore(limit)) {
					limit = dependentLatestStart;
				}
			}
			latestFinish.put(id, limit);
		}

		Map<Long, TaskSchedule> result = new HashMap<>();
		for (long id : order) {
			if (!earliestFinish.containsKey(id)) {
				continue;
			}
			int slack = (int) ChronoUnit.DAYS.between(earliestFinish.get(id), latestFinish.get(id));
			result.put(id, new TaskSchedule(earliestStart.get(id), earliestFinish.get(id), latestFinish.get(id),
					graph.node(id).effectiveStartDeadline(), slack));
		}
		return result;
	}

	private static LocalDate later(LocalDate a, LocalDate b) {
		return a.isAfter(b) ? a : b;
	}
}
