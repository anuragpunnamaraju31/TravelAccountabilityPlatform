package com.travelaccountability.backend.task;

import java.util.List;

/** Thrown when a dependency edge would create (or the graph already contains) a cycle. */
public class DependencyCycleException extends RuntimeException {

	private final List<Long> cycle;

	/** @param cycle task ids along the cycle; first and last are equal when the full path is known */
	public DependencyCycleException(List<Long> cycle) {
		super("Task dependencies contain a cycle: " + cycle);
		this.cycle = List.copyOf(cycle);
	}

	public List<Long> getCycle() {
		return cycle;
	}
}
