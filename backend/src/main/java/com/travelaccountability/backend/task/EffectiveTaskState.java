package com.travelaccountability.backend.task;

import java.util.List;

/** Status derived from the graph and today's date, plus the prerequisites causing a BLOCKED status. */
public record EffectiveTaskState(TaskStatus status, List<Long> blockingPrerequisiteIds) {
}
