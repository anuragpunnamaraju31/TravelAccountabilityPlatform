package com.travelaccountability.backend.task;

import com.travelaccountability.backend.trip.Trip;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "task_dependencies",
		uniqueConstraints = @UniqueConstraint(name = "uk_task_dep",
				columnNames = { "prerequisite_task_id", "dependent_task_id" }))
public class TaskDependency {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "trip_id", nullable = false)
	private Trip trip;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "prerequisite_task_id", nullable = false)
	private Task prerequisiteTask;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "dependent_task_id", nullable = false)
	private Task dependentTask;

	protected TaskDependency() {
	}

	public TaskDependency(Trip trip, Task prerequisiteTask, Task dependentTask) {
		this.trip = trip;
		this.prerequisiteTask = prerequisiteTask;
		this.dependentTask = dependentTask;
	}

	public Long getId() { return id; }
	public Trip getTrip() { return trip; }
	public Task getPrerequisiteTask() { return prerequisiteTask; }
	public Task getDependentTask() { return dependentTask; }

	public DependencyEdge toEdge() {
		return new DependencyEdge(prerequisiteTask.getId(), dependentTask.getId());
	}
}
