package com.travelaccountability.backend.task;

/** Directed edge: {@code prerequisiteId} must be done before {@code dependentId}. */
public record DependencyEdge(long prerequisiteId, long dependentId) {
}
