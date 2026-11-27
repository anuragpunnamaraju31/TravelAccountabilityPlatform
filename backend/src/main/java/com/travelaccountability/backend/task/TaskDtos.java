package com.travelaccountability.backend.task;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class TaskDtos {

	private TaskDtos() {
	}

	public record CreateTaskRequest(@NotBlank @Size(max = 200) String title, @Size(max = 5000) String description,
			@NotBlank @Size(max = 50) String taskType, @NotNull TaskPriority priority, @NotNull LocalDate deadline,
			@Min(0) @Max(3650) Integer estimatedLeadDays,
			@DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal estimatedCost, Boolean mandatory) {
	}

	/**
	 * Partial update: only non-null fields change. {@code status} may be PENDING, IN_PROGRESS, COMPLETED or
	 * SKIPPED; BLOCKED and OVERDUE are derived by the server and cannot be set.
	 * {@code verificationReference} (PNR, booking id, policy number or confirmation note) is required to complete a
	 * mandatory HIGH or CRITICAL task.
	 */
	public record UpdateTaskRequest(@Size(min = 1, max = 200) String title, @Size(max = 5000) String description,
			TaskPriority priority, TaskStatus status, LocalDate deadline, @Min(0) @Max(3650) Integer estimatedLeadDays,
			@DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal estimatedCost, Boolean mandatory,
			@Size(max = 255) String verificationReference) {
	}

	public record CreateDependencyRequest(@NotNull Long prerequisiteTaskId, @NotNull Long dependentTaskId) {
	}

	public record DependencyResponse(long id, long prerequisiteTaskId, long dependentTaskId) {
	}

	/**
	 * @param status                stored status as set by the traveller
	 * @param effectiveStatus       status derived from dependencies and today's date (BLOCKED, OVERDUE, ...)
	 * @param blockingPrerequisiteIds mandatory unresolved prerequisites when effectiveStatus is BLOCKED
	 * @param effectiveStartDeadline deadline minus estimated lead days
	 * @param verificationReference  proof supplied when the task was completed (null if none)
	 * @param verifiedAt            when the proof was recorded (UTC)
	 */
	public record TaskResponse(long id, String title, String description, String taskType, TaskPriority priority,
			TaskStatus status, TaskStatus effectiveStatus, List<Long> blockingPrerequisiteIds, LocalDate deadline,
			int estimatedLeadDays, LocalDate effectiveStartDeadline, BigDecimal estimatedCost, boolean mandatory,
			Instant completedAt, String verificationReference, Instant verifiedAt) {
	}

	/** Tasks are listed in topological execution order (prerequisites first). */
	public record TaskListResponse(List<TaskResponse> tasks, List<Long> executionOrder,
			List<DependencyResponse> dependencies) {
	}
}
