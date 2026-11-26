package com.travelaccountability.backend.task;

import java.util.List;
import java.util.Map;

/**
 * A validated, acyclic task graph with a topological order. Build it with
 * {@link TaskDependencyGraphService#build}. Immutable.
 *
 * @param nodes         tasks by id
 * @param prerequisites task id to its direct prerequisites (sorted by id)
 * @param dependents    task id to its direct dependents (sorted by id)
 * @param order         topological order (prerequisites always before dependents)
 */
public record TaskGraph(Map<Long, TaskNode> nodes, Map<Long, List<Long>> prerequisites,
		Map<Long, List<Long>> dependents, List<Long> order) {

	public TaskNode node(long id) {
		return nodes.get(id);
	}

	/** Direct prerequisites that currently hold {@code id} back: mandatory and not yet resolved. */
	public List<Long> constrainingPrerequisites(long id) {
		return prerequisites.get(id).stream()
				.filter(p -> nodes.get(p).mandatory() && !nodes.get(p).resolved())
				.toList();
	}

	/** Direct dependents that {@code id} holds back: empty unless {@code id} is mandatory and unresolved. */
	public List<Long> constrainedDependents(long id) {
		TaskNode self = nodes.get(id);
		if (!self.mandatory() || self.resolved()) {
			return List.of();
		}
		return dependents.get(id).stream().filter(d -> !nodes.get(d).resolved()).toList();
	}
}
