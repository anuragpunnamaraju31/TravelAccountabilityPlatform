package com.travelaccountability.backend.task;

import static com.travelaccountability.backend.testsupport.Fixtures.TODAY;
import static com.travelaccountability.backend.testsupport.Fixtures.d;
import static com.travelaccountability.backend.testsupport.Fixtures.edge;
import static com.travelaccountability.backend.testsupport.Fixtures.task;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TaskDependencyGraphServiceTest {

	private final TaskDependencyGraphService service = new TaskDependencyGraphService();
	private final TaskScheduleAnalyzer analyzer = new TaskScheduleAnalyzer();

	// ---- cycle detection -------------------------------------------------------------------

	@Test
	void rejectsDirectSelfLoop() {
		assertThatThrownBy(() -> service.assertEdgeAllowed(List.of(), edge(1, 1)))
				.isInstanceOf(DependencyCycleException.class)
				.satisfies(e -> assertThat(((DependencyCycleException) e).getCycle()).containsExactly(1L, 1L));
	}

	@Test
	void rejectsSelfLoopWhenBuildingGraph() {
		assertThatThrownBy(() -> service.build(List.of(task(1).build()), List.of(edge(1, 1))))
				.isInstanceOf(DependencyCycleException.class);
	}

	@Test
	void rejectsTwoNodeCycle() {
		assertThatThrownBy(() -> service.assertEdgeAllowed(List.of(edge(1, 2)), edge(2, 1)))
				.isInstanceOf(DependencyCycleException.class)
				.satisfies(e -> {
					List<Long> cycle = ((DependencyCycleException) e).getCycle();
					assertThat(cycle.getFirst()).isEqualTo(cycle.getLast());
					assertThat(cycle).containsExactly(2L, 1L, 2L);
				});
	}

	@Test
	void rejectsThreeNodeCycleAtoBtoCtoA() {
		// A=1, B=2, C=3 with A->B and B->C present; adding C->A closes the cycle.
		assertThatThrownBy(() -> service.assertEdgeAllowed(List.of(edge(1, 2), edge(2, 3)), edge(3, 1)))
				.isInstanceOf(DependencyCycleException.class)
				.satisfies(e -> {
					List<Long> cycle = ((DependencyCycleException) e).getCycle();
					assertThat(cycle).containsExactly(3L, 1L, 2L, 3L);
				});
	}

	@Test
	void rejectsExistingCycleWhenBuildingGraph() {
		List<TaskNode> tasks = List.of(task(1).build(), task(2).build(), task(3).build(), task(4).build());
		assertThatThrownBy(() -> service.build(tasks, List.of(edge(1, 2), edge(2, 3), edge(3, 1), edge(3, 4))))
				.isInstanceOf(DependencyCycleException.class)
				.satisfies(e -> {
					List<Long> cycle = ((DependencyCycleException) e).getCycle();
					assertThat(cycle.getFirst()).isEqualTo(cycle.getLast());
					assertThat(cycle).contains(1L, 2L, 3L).doesNotContain(4L);
				});
	}

	@Test
	void acceptsEdgeThatKeepsGraphAcyclic() {
		assertThatCode(() -> service.assertEdgeAllowed(List.of(edge(1, 2), edge(2, 3)), edge(1, 3)))
				.doesNotThrowAnyException();
	}

	@Test
	void rejectsEdgeToUnknownTask() {
		assertThatThrownBy(() -> service.build(List.of(task(1).build()), List.of(edge(1, 99))))
				.isInstanceOf(IllegalArgumentException.class);
	}

	// ---- topological order -----------------------------------------------------------------

	@Test
	void topologicalOrderPlacesPrerequisitesFirst() {
		// diamond: 1 -> 2, 1 -> 3, 2 -> 4, 3 -> 4, plus an isolated task 5
		List<TaskNode> tasks = List.of(task(4).build(), task(3).build(), task(5).build(), task(2).build(),
				task(1).build());
		List<DependencyEdge> edges = List.of(edge(3, 4), edge(2, 4), edge(1, 3), edge(1, 2));

		List<Long> order = service.topologicalOrder(tasks, edges);

		assertThat(order).containsExactlyInAnyOrder(1L, 2L, 3L, 4L, 5L);
		for (DependencyEdge e : edges) {
			assertThat(order.indexOf(e.prerequisiteId())).isLessThan(order.indexOf(e.dependentId()));
		}
	}

	@Test
	void topologicalOrderIsDeterministicAndBreaksTiesByDeadlineThenId() {
		List<TaskNode> tasks = List.of(task(1).deadline("2026-03-10").build(), task(2).deadline("2026-03-05").build(),
				task(3).deadline("2026-03-05").build());
		assertThat(service.topologicalOrder(tasks, List.of())).containsExactly(2L, 3L, 1L);
		assertThat(service.topologicalOrder(tasks.reversed(), List.of())).containsExactly(2L, 3L, 1L);
	}

	// ---- effective status / blocked propagation --------------------------------------------

	@Test
	void incompleteMandatoryPrerequisiteBlocksDependentsTransitively() {
		List<TaskNode> tasks = List.of(task(1).build(), task(2).build(), task(3).build());
		TaskGraph graph = service.build(tasks, List.of(edge(1, 2), edge(2, 3)));

		Map<Long, EffectiveTaskState> states = service.resolveEffectiveStatuses(graph, TODAY);

		assertThat(states.get(1L).status()).isEqualTo(TaskStatus.PENDING);
		assertThat(states.get(2L).status()).isEqualTo(TaskStatus.BLOCKED);
		assertThat(states.get(2L).blockingPrerequisiteIds()).containsExactly(1L);
		assertThat(states.get(3L).status()).isEqualTo(TaskStatus.BLOCKED);
		assertThat(states.get(3L).blockingPrerequisiteIds()).containsExactly(2L);
	}

	@Test
	void completingThePrerequisiteUnblocksOnlyTheNextLink() {
		List<TaskNode> tasks = List.of(task(1).done().build(), task(2).build(), task(3).build());
		Map<Long, EffectiveTaskState> states = service.resolveEffectiveStatuses(
				service.build(tasks, List.of(edge(1, 2), edge(2, 3))), TODAY);

		assertThat(states.get(1L).status()).isEqualTo(TaskStatus.COMPLETED);
		assertThat(states.get(2L).status()).isEqualTo(TaskStatus.PENDING);
		assertThat(states.get(3L).status()).isEqualTo(TaskStatus.BLOCKED);
	}

	@Test
	void optionalOrSkippedPrerequisitesDoNotBlock() {
		List<TaskNode> tasks = List.of(task(1).optional().build(), task(2).status(TaskStatus.SKIPPED).build(),
				task(3).build());
		Map<Long, EffectiveTaskState> states = service.resolveEffectiveStatuses(
				service.build(tasks, List.of(edge(1, 3), edge(2, 3))), TODAY);

		assertThat(states.get(3L).status()).isEqualTo(TaskStatus.PENDING);
	}

	@Test
	void incompleteTaskPastDeadlineIsOverdueButCompletedOneIsNot() {
		List<TaskNode> tasks = List.of(task(1).deadline("2026-02-20").build(),
				task(2).deadline("2026-02-20").done().build(), task(3).deadline("2026-03-01").build());
		Map<Long, EffectiveTaskState> states = service.resolveEffectiveStatuses(service.build(tasks, List.of()), TODAY);

		assertThat(states.get(1L).status()).isEqualTo(TaskStatus.OVERDUE);
		assertThat(states.get(2L).status()).isEqualTo(TaskStatus.COMPLETED);
		assertThat(states.get(3L).status()).as("deadline == today is not yet overdue").isEqualTo(TaskStatus.PENDING);
	}

	@Test
	void blockedTakesPrecedenceOverOverdueAndInProgressIsPreserved() {
		List<TaskNode> tasks = List.of(task(1).build(), task(2).deadline("2026-02-20").build(),
				task(3).status(TaskStatus.IN_PROGRESS).build());
		Map<Long, EffectiveTaskState> states = service.resolveEffectiveStatuses(
				service.build(tasks, List.of(edge(1, 2))), TODAY);

		assertThat(states.get(2L).status()).isEqualTo(TaskStatus.BLOCKED);
		assertThat(states.get(3L).status()).isEqualTo(TaskStatus.IN_PROGRESS);
	}

	// ---- effective lead-time risk ----------------------------------------------------------

	@Test
	void detectsInfeasibilityBeforeTheNominalDeadlinePasses() {
		// deadline 03-12 is in the future, but a 14-day lead time needed a start by 02-26.
		TaskNode vaccination = task(1).deadline("2026-03-12").lead(14).build();
		TaskGraph graph = service.build(List.of(vaccination), List.of());

		TaskSchedule s = analyzer.analyze(graph, TODAY, d("2026-03-30")).get(1L);

		assertThat(vaccination.effectiveStartDeadline()).isEqualTo(d("2026-02-26"));
		assertThat(service.resolveEffectiveStatuses(graph, TODAY).get(1L).status()).isEqualTo(TaskStatus.PENDING);
		assertThat(s.earliestFinish()).isEqualTo(d("2026-03-15"));
		assertThat(s.floatDays()).isEqualTo(-3);
		assertThat(s.infeasible()).isTrue();
	}

	@Test
	void prerequisiteLeadTimePropagatesInfeasibilityToDependents() {
		// passport (21d) -> visa (10d): each deadline looks fine alone, the chain does not fit.
		TaskNode passport = task(1).deadline("2026-03-20").lead(21).build();
		TaskNode visa = task(2).deadline("2026-03-22").lead(10).build();
		TaskGraph graph = service.build(List.of(passport, visa), List.of(edge(1, 2)));

		Map<Long, TaskSchedule> schedules = analyzer.analyze(graph, TODAY, d("2026-03-25"));

		assertThat(schedules.get(1L).infeasible()).isTrue();
		assertThat(schedules.get(2L).earliestStart()).isEqualTo(d("2026-03-22"));
		assertThat(schedules.get(2L).infeasible()).isTrue();
	}

	@Test
	void feasibleChainHasNonNegativeFloatAndCompletedTasksAreExcluded() {
		TaskNode done = task(1).done().deadline("2026-02-01").lead(30).build();
		TaskNode next = task(2).deadline("2026-03-20").lead(5).build();
		TaskGraph graph = service.build(List.of(done, next), List.of(edge(1, 2)));

		Map<Long, TaskSchedule> schedules = analyzer.analyze(graph, TODAY, d("2026-04-01"));

		assertThat(schedules).containsOnlyKeys(2L);
		assertThat(schedules.get(2L).floatDays()).isEqualTo(14);
	}
}
