package com.travelaccountability.backend.task;

import java.time.LocalDate;

/**
 * Critical-path-method schedule for one unresolved task.
 *
 * @param earliestStart         earliest feasible start: today, or when constraining prerequisites can finish
 * @param earliestFinish        earliestStart + estimated lead days
 * @param latestFinish          latest finish that still honours the task deadline, departure and dependents
 * @param effectiveStartDeadline nominal deadline minus lead days
 * @param floatDays             latestFinish - earliestFinish; negative means the schedule is infeasible
 */
public record TaskSchedule(LocalDate earliestStart, LocalDate earliestFinish, LocalDate latestFinish,
		LocalDate effectiveStartDeadline, int floatDays) {

	public boolean infeasible() {
		return floatDays < 0;
	}
}
