package com.travelaccountability.backend.task;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.stereotype.Service;

/**
 * Deterministic, stateless operations on the task dependency graph: cycle validation,
 * topological ordering (Kahn's algorithm) and effective status resolution.
 */
@Service
public class TaskDependencyGraphService {

	/**
	 * Checks whether {@code newEdge} may be added to {@code existing} without creating a cycle.
	 * An edge p -> d closes a cycle exactly when d can already reach p (or p == d).
	 *
	 * @throws DependencyCycleException with the offending cycle path
	 */
	public void assertEdgeAllowed(Collection<DependencyEdge> existing, DependencyEdge newEdge) {
		long p = newEdge.prerequisiteId();
		long d = newEdge.dependentId();
		if (p == d) {
			throw new DependencyCycleException(List.of(p, p));
		}
		Map<Long, List<Long>> adjacency = new HashMap<>();
		for (DependencyEdge e : existing) {
			adjacency.computeIfAbsent(e.prerequisiteId(), k -> new ArrayList<>()).add(e.dependentId());
		}
		// BFS from d looking for p.
		Map<Long, Long> parent = new HashMap<>();
		Deque<Long> queue = new ArrayDeque<>(List.of(d));
		Set<Long> seen = new HashSet<>(List.of(d));
		while (!queue.isEmpty()) {
			long current = queue.poll();
			if (current == p) {
				List<Long> path = new ArrayList<>();
				for (Long n = p; n != null; n = parent.get(n)) {
					path.add(0, n);
				}
				List<Long> cycle = new ArrayList<>();
				cycle.add(p);
				cycle.addAll(path);
				throw new DependencyCycleException(cycle);
			}
			for (long next : adjacency.getOrDefault(current, List.of())) {
				if (seen.add(next)) {
					parent.put(next, current);
					queue.add(next);
				}
			}
		}
	}

	/**
	 * Validates and indexes the graph.
	 *
	 * @throws DependencyCycleException  if the edges contain a cycle (including a self-loop)
	 * @throws IllegalArgumentException  if an edge references an unknown task or ids are duplicated
	 */
	public TaskGraph build(Collection<TaskNode> tasks, Collection<DependencyEdge> edges) {
		Map<Long, TaskNode> nodes = new TreeMap<>();
		for (TaskNode t : tasks) {
			if (nodes.put(t.id(), t) != null) {
				throw new IllegalArgumentException("Duplicate task id " + t.id());
			}
		}
		Map<Long, Set<Long>> prereqs = new HashMap<>();
		Map<Long, Set<Long>> deps = new HashMap<>();
		for (long id : nodes.keySet()) {
			prereqs.put(id, new TreeSet<>());
			deps.put(id, new TreeSet<>());
		}
		for (DependencyEdge e : edges) {
			if (!nodes.containsKey(e.prerequisiteId()) || !nodes.containsKey(e.dependentId())) {
				throw new IllegalArgumentException("Edge references unknown task: " + e);
			}
			if (e.prerequisiteId() == e.dependentId()) {
				throw new DependencyCycleException(List.of(e.prerequisiteId(), e.prerequisiteId()));
			}
			prereqs.get(e.dependentId()).add(e.prerequisiteId());
			deps.get(e.prerequisiteId()).add(e.dependentId());
		}

		// Kahn's algorithm; ties broken by (deadline, id) so the order is fully deterministic.
		Map<Long, Integer> inDegree = new HashMap<>();
		prereqs.forEach((id, p) -> inDegree.put(id, p.size()));
		Comparator<Long> tieBreak = Comparator.<Long, LocalDate>comparing(id -> nodes.get(id).deadline())
				.thenComparing(Comparator.naturalOrder());
		PriorityQueue<Long> ready = new PriorityQueue<>(tieBreak);
		inDegree.forEach((id, deg) -> {
			if (deg == 0) {
				ready.add(id);
			}
		});
		List<Long> order = new ArrayList<>();
		while (!ready.isEmpty()) {
			long id = ready.poll();
			order.add(id);
			for (long dep : deps.get(id)) {
				if (inDegree.merge(dep, -1, Integer::sum) == 0) {
					ready.add(dep);
				}
			}
		}
		if (order.size() != nodes.size()) {
			Set<Long> leftover = new TreeSet<>(nodes.keySet());
			leftover.removeAll(order);
			throw new DependencyCycleException(findCycle(deps, leftover));
		}

		Map<Long, List<Long>> prereqLists = new HashMap<>();
		Map<Long, List<Long>> depLists = new HashMap<>();
		prereqs.forEach((id, s) -> prereqLists.put(id, List.copyOf(s)));
		deps.forEach((id, s) -> depLists.put(id, List.copyOf(s)));
		return new TaskGraph(Map.copyOf(nodes), Map.copyOf(prereqLists), Map.copyOf(depLists), List.copyOf(order));
	}

	/** Valid topological execution order (prerequisites first). */
	public List<Long> topologicalOrder(Collection<TaskNode> tasks, Collection<DependencyEdge> edges) {
		return build(tasks, edges).order();
	}

	/**
	 * Resolves the status each task effectively has today:
	 * <ul>
	 *   <li>COMPLETED / SKIPPED stay as they are;</li>
	 *   <li>otherwise BLOCKED if any <em>mandatory</em> direct prerequisite is unresolved (this
	 *       propagates down chains, because an unresolved task keeps blocking its dependents);</li>
	 *   <li>otherwise OVERDUE if the deadline is before {@code today};</li>
	 *   <li>otherwise IN_PROGRESS if it was stored as such, else PENDING.</li>
	 * </ul>
	 * BLOCKED takes precedence over OVERDUE so the root cause is surfaced; lateness of a blocked
	 * task is still visible through its deadline and the schedule analysis.
	 */
	public Map<Long, EffectiveTaskState> resolveEffectiveStatuses(TaskGraph graph, LocalDate today) {
		Map<Long, EffectiveTaskState> result = new LinkedHashMap<>();
		for (long id : graph.order()) {
			TaskNode task = graph.node(id);
			if (task.resolved()) {
				result.put(id, new EffectiveTaskState(task.status(), List.of()));
				continue;
			}
			List<Long> blockers = graph.constrainingPrerequisites(id);
			if (!blockers.isEmpty()) {
				result.put(id, new EffectiveTaskState(TaskStatus.BLOCKED, blockers));
			} else if (task.deadline().isBefore(today)) {
				result.put(id, new EffectiveTaskState(TaskStatus.OVERDUE, List.of()));
			} else {
				TaskStatus s = task.status() == TaskStatus.IN_PROGRESS ? TaskStatus.IN_PROGRESS : TaskStatus.PENDING;
				result.put(id, new EffectiveTaskState(s, List.of()));
			}
		}
		return result;
	}

	/** DFS restricted to {@code candidates} (all of which lie on or downstream of a cycle). */
	private List<Long> findCycle(Map<Long, Set<Long>> deps, Set<Long> candidates) {
		Map<Long, Integer> state = new HashMap<>(); // 1 = on stack, 2 = done
		Deque<Long> stack = new ArrayDeque<>();
		for (long start : candidates) {
			List<Long> cycle = dfs(start, deps, candidates, state, stack);
			if (cycle != null) {
				return cycle;
			}
		}
		return new ArrayList<>(candidates);
	}

	private List<Long> dfs(long node, Map<Long, Set<Long>> deps, Set<Long> candidates, Map<Long, Integer> state,
			Deque<Long> stack) {
		Integer s = state.get(node);
		if (s != null && s == 2) {
			return null;
		}
		if (s != null && s == 1) {
			List<Long> path = new ArrayList<>(stack);
			java.util.Collections.reverse(path);
			List<Long> cycle = new ArrayList<>(path.subList(path.indexOf(node), path.size()));
			cycle.add(node);
			return cycle;
		}
		state.put(node, 1);
		stack.push(node);
		for (long next : deps.get(node)) {
			if (candidates.contains(next)) {
				List<Long> cycle = dfs(next, deps, candidates, state, stack);
				if (cycle != null) {
					return cycle;
				}
			}
		}
		stack.pop();
		state.put(node, 2);
		return null;
	}
}
