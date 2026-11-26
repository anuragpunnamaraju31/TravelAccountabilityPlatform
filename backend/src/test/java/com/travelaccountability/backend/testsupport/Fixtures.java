package com.travelaccountability.backend.testsupport;

import com.travelaccountability.backend.accountability.BudgetPosition;
import com.travelaccountability.backend.accountability.ReadinessInput;
import com.travelaccountability.backend.task.DependencyEdge;
import com.travelaccountability.backend.task.TaskNode;
import com.travelaccountability.backend.task.TaskPriority;
import com.travelaccountability.backend.task.TaskStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Terse builders for engine tests. Defaults: MEDIUM priority, PENDING, mandatory, lead 1 day, cost 0. */
public final class Fixtures {

	public static final LocalDate TODAY = LocalDate.of(2026, 3, 1);

	private Fixtures() {
	}

	public static LocalDate d(String iso) {
		return LocalDate.parse(iso);
	}

	public static TaskBuilder task(long id) {
		return new TaskBuilder(id);
	}

	public static DependencyEdge edge(long prerequisite, long dependent) {
		return new DependencyEdge(prerequisite, dependent);
	}

	public static BudgetPosition noBudget() {
		return BudgetPosition.unlimited("EUR");
	}

	public static BudgetPosition budget(String cap, String spent, String reserve) {
		return new BudgetPosition("EUR", new BigDecimal(cap), new BigDecimal(spent), new BigDecimal(reserve));
	}

	public static ReadinessInput input(String departure, BudgetPosition budget, List<TaskNode> tasks,
			DependencyEdge... edges) {
		return new ReadinessInput(TODAY, d(departure), tasks, List.of(edges), budget);
	}

	public static final class TaskBuilder {

		private final long id;
		private String title;
		private TaskPriority priority = TaskPriority.MEDIUM;
		private TaskStatus status = TaskStatus.PENDING;
		private LocalDate deadline = d("2026-03-20");
		private int lead = 1;
		private BigDecimal cost = BigDecimal.ZERO.setScale(2);
		private boolean mandatory = true;

		private TaskBuilder(long id) {
			this.id = id;
			this.title = "T" + id;
		}

		public TaskBuilder title(String t) { this.title = t; return this; }
		public TaskBuilder priority(TaskPriority p) { this.priority = p; return this; }
		public TaskBuilder status(TaskStatus s) { this.status = s; return this; }
		public TaskBuilder done() { this.status = TaskStatus.COMPLETED; return this; }
		public TaskBuilder deadline(String iso) { this.deadline = d(iso); return this; }
		public TaskBuilder lead(int days) { this.lead = days; return this; }
		public TaskBuilder cost(String c) { this.cost = new BigDecimal(c); return this; }
		public TaskBuilder optional() { this.mandatory = false; return this; }

		public TaskNode build() {
			return new TaskNode(id, title, priority, status, deadline, lead, cost, mandatory);
		}
	}
}
