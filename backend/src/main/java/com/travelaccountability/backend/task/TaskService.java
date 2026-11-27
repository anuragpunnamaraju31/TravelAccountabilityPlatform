package com.travelaccountability.backend.task;

import com.travelaccountability.backend.common.ApiException;
import com.travelaccountability.backend.common.MoneyUtil;
import com.travelaccountability.backend.task.TaskDtos.CreateDependencyRequest;
import com.travelaccountability.backend.task.TaskDtos.CreateTaskRequest;
import com.travelaccountability.backend.task.TaskDtos.DependencyResponse;
import com.travelaccountability.backend.task.TaskDtos.TaskListResponse;
import com.travelaccountability.backend.task.TaskDtos.TaskResponse;
import com.travelaccountability.backend.task.TaskDtos.UpdateTaskRequest;
import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.trip.TripAccessService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Task and dependency orchestration. Business rules live in the deterministic graph service. */
@Service
public class TaskService {

	private static final Set<TaskStatus> SETTABLE = EnumSet.of(TaskStatus.PENDING, TaskStatus.IN_PROGRESS,
			TaskStatus.COMPLETED, TaskStatus.SKIPPED);

	private final TripAccessService access;
	private final TaskRepository tasks;
	private final TaskDependencyRepository dependencies;
	private final TaskDependencyGraphService graphService;
	private final Clock clock;

	public TaskService(TripAccessService access, TaskRepository tasks, TaskDependencyRepository dependencies,
			TaskDependencyGraphService graphService, Clock clock) {
		this.access = access;
		this.tasks = tasks;
		this.dependencies = dependencies;
		this.graphService = graphService;
		this.clock = clock;
	}

	@Transactional
	public TaskResponse create(long tripId, CreateTaskRequest r) {
		Trip trip = access.requireOwned(tripId);
		Task task = new Task(trip, r.title().trim(), r.taskType().trim(), r.priority(), r.deadline());
		task.setDescription(r.description());
		if (r.estimatedLeadDays() != null) {
			task.setEstimatedLeadDays(r.estimatedLeadDays());
		}
		if (r.estimatedCost() != null) {
			task.setEstimatedCost(MoneyUtil.round(r.estimatedCost()));
		}
		if (r.mandatory() != null) {
			task.setMandatory(r.mandatory());
		}
		tasks.save(task);
		return listOf(trip.getId()).tasks().stream().filter(t -> t.id() == task.getId()).findFirst().orElseThrow();
	}

	@Transactional(readOnly = true)
	public TaskListResponse list(long tripId) {
		Trip trip = access.requireOwned(tripId);
		return listOf(trip.getId());
	}

	@Transactional
	public TaskResponse update(long tripId, long taskId, UpdateTaskRequest r) {
		Trip trip = access.requireOwned(tripId);
		Task task = requireTask(trip.getId(), taskId);

		if (r.title() != null) {
			task.setTitle(r.title().trim());
		}
		if (r.description() != null) {
			task.setDescription(r.description());
		}
		if (r.priority() != null) {
			task.setPriority(r.priority());
		}
		if (r.deadline() != null) {
			task.setDeadline(r.deadline());
		}
		if (r.estimatedLeadDays() != null) {
			task.setEstimatedLeadDays(r.estimatedLeadDays());
		}
		if (r.estimatedCost() != null) {
			task.setEstimatedCost(MoneyUtil.round(r.estimatedCost()));
		}
		if (r.mandatory() != null) {
			task.setMandatory(r.mandatory());
		}
		if (r.status() != null) {
			applyStatus(trip.getId(), task, r.status(), r.verificationReference());
		} else if (r.verificationReference() != null && task.getStatus() == TaskStatus.COMPLETED) {
			recordVerification(task, r.verificationReference());
		}
		if (task.getStatus() == TaskStatus.SKIPPED && task.isMandatory()) {
			throw ApiException.badRequest("MANDATORY_TASK_CANNOT_BE_SKIPPED",
					"Only optional tasks can be skipped. Mark the task optional first if you really want to drop it.");
		}
		tasks.save(task);
		return listOf(trip.getId()).tasks().stream().filter(t -> t.id() == taskId).findFirst().orElseThrow();
	}

	@Transactional
	public void delete(long tripId, long taskId) {
		Trip trip = access.requireOwned(tripId);
		Task task = requireTask(trip.getId(), taskId);
		for (TaskDependency d : dependencies.findByTripId(trip.getId())) {
			if (d.getPrerequisiteTask().getId().equals(taskId) || d.getDependentTask().getId().equals(taskId)) {
				dependencies.delete(d);
			}
		}
		tasks.delete(task);
	}

	@Transactional
	public DependencyResponse addDependency(long tripId, CreateDependencyRequest r) {
		Trip trip = access.requireOwned(tripId);
		Task prerequisite = requireTask(trip.getId(), r.prerequisiteTaskId());
		Task dependent = requireTask(trip.getId(), r.dependentTaskId());
		if (dependencies.existsByPrerequisiteTaskIdAndDependentTaskId(prerequisite.getId(), dependent.getId())) {
			throw ApiException.conflict("DEPENDENCY_EXISTS", "This dependency already exists.");
		}
		List<DependencyEdge> existing = edges(trip.getId());
		graphService.assertEdgeAllowed(existing, new DependencyEdge(prerequisite.getId(), dependent.getId()));
		TaskDependency saved = dependencies.save(new TaskDependency(trip, prerequisite, dependent));
		return toResponse(saved);
	}

	@Transactional
	public void removeDependency(long tripId, long dependencyId) {
		Trip trip = access.requireOwned(tripId);
		TaskDependency d = dependencies.findByIdAndTripId(dependencyId, trip.getId())
				.orElseThrow(() -> ApiException.notFound("DEPENDENCY_NOT_FOUND", "Dependency not found."));
		dependencies.delete(d);
	}

	// ---- snapshots shared with the accountability engines ------------------------------------

	public List<TaskNode> nodes(long tripId) {
		return tasks.findByTripIdOrderByDeadlineAscIdAsc(tripId).stream().map(Task::toNode).toList();
	}

	public List<DependencyEdge> edges(long tripId) {
		return dependencies.findByTripId(tripId).stream().map(TaskDependency::toEdge).toList();
	}

	public Task requireTask(long tripId, long taskId) {
		return tasks.findByIdAndTripId(taskId, tripId)
				.orElseThrow(() -> ApiException.notFound("TASK_NOT_FOUND", "Task not found."));
	}

	/** Completed mandatory HIGH/CRITICAL tasks that have no recorded proof (e.g. completed before they were upgraded). */
	public List<Task> unverifiedCompletedMandatory(long tripId) {
		return tasks.findByTripIdOrderByDeadlineAscIdAsc(tripId).stream()
				.filter(t -> t.getStatus() == TaskStatus.COMPLETED && requiresVerification(t)
						&& (t.getVerificationReference() == null || t.getVerificationReference().isBlank()))
				.toList();
	}

	public void save(Task task) {
		tasks.save(task);
	}

	// ---- internals ---------------------------------------------------------------------------

	private void applyStatus(long tripId, Task task, TaskStatus requested, String verificationReference) {
		if (!SETTABLE.contains(requested)) {
			throw ApiException.badRequest("INVALID_STATUS",
					requested + " is derived from dependencies and deadlines and cannot be set directly.");
		}
		if (requested == TaskStatus.COMPLETED) {
			TaskGraph graph = graphService.build(nodes(tripId), edges(tripId));
			List<Long> blockers = graph.constrainingPrerequisites(task.getId());
			if (!blockers.isEmpty()) {
				throw new ApiException(org.springframework.http.HttpStatus.CONFLICT, "PREREQUISITES_INCOMPLETE",
						"Complete the mandatory prerequisite tasks first.", Map.of("blockingPrerequisiteIds", blockers));
			}
			String proof = verificationReference != null && !verificationReference.isBlank() ? verificationReference.trim()
					: task.getVerificationReference();
			if (requiresVerification(task) && (proof == null || proof.isBlank())) {
				throw ApiException.badRequest("VERIFICATION_REFERENCE_REQUIRED",
						"Completing '" + task.getTitle() + "' (" + task.getPriority() + " priority, mandatory) needs proof: "
								+ "send verificationReference with a booking ID, PNR, policy number or short confirmation note.");
			}
			if (task.getStatus() != TaskStatus.COMPLETED) {
				task.setCompletedAt(Instant.now(clock));
			}
			if (verificationReference != null && !verificationReference.isBlank()) {
				recordVerification(task, verificationReference);
			}
		} else {
			task.setCompletedAt(null);
			task.setVerification(null, null);
		}
		task.setStatus(requested);
	}

	/** Mandatory HIGH/CRITICAL tasks cannot be marked complete on trust alone. */
	public static boolean requiresVerification(Task task) {
		return task.isMandatory() && (task.getPriority() == TaskPriority.HIGH || task.getPriority() == TaskPriority.CRITICAL);
	}

	private void recordVerification(Task task, String reference) {
		task.setVerification(reference.trim(), Instant.now(clock));
	}

	private TaskListResponse listOf(long tripId) {
		List<Task> all = tasks.findByTripIdOrderByDeadlineAscIdAsc(tripId);
		List<TaskNode> nodes = all.stream().map(Task::toNode).toList();
		List<TaskDependency> deps = dependencies.findByTripId(tripId);
		TaskGraph graph = graphService.build(nodes, deps.stream().map(TaskDependency::toEdge).toList());
		Map<Long, EffectiveTaskState> states = graphService.resolveEffectiveStatuses(graph, LocalDate.now(clock));
		Map<Long, Task> byId = new java.util.HashMap<>();
		all.forEach(t -> byId.put(t.getId(), t));

		List<TaskResponse> ordered = graph.order().stream().map(id -> toResponse(byId.get(id), states.get(id))).toList();
		List<DependencyResponse> depResponses = deps.stream()
				.sorted(Comparator.comparing(TaskDependency::getId)).map(this::toResponse).toList();
		return new TaskListResponse(ordered, graph.order(), depResponses);
	}

	private TaskResponse toResponse(Task t, EffectiveTaskState s) {
		return new TaskResponse(t.getId(), t.getTitle(), t.getDescription(), t.getTaskType(), t.getPriority(),
				t.getStatus(), s.status(), s.blockingPrerequisiteIds(), t.getDeadline(), t.getEstimatedLeadDays(),
				t.getDeadline().minusDays(t.getEstimatedLeadDays()), t.getEstimatedCost(), t.isMandatory(),
				t.getCompletedAt(), t.getVerificationReference(), t.getVerifiedAt());
	}

	private DependencyResponse toResponse(TaskDependency d) {
		return new DependencyResponse(d.getId(), d.getPrerequisiteTask().getId(), d.getDependentTask().getId());
	}
}
