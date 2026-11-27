package com.travelaccountability.backend.task;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelaccountability.backend.task.StarterTaskTimelineGenerator.PlannedTask;
import com.travelaccountability.backend.task.StarterTaskTimelineGenerator.PlannedTimeline;
import com.travelaccountability.backend.trip.AccommodationTier;
import com.travelaccountability.backend.trip.TravelMode;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Pure planning step of the starter timeline; persistence is covered by the API tests. */
class StarterTaskTimelineGeneratorTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 3, 1);
	private static final LocalDate DEPARTURE = LocalDate.of(2026, 5, 1);
	private final StarterTaskTimelineGenerator generator = new StarterTaskTimelineGenerator(null, null, Clock.systemUTC());

	private Map<String, PlannedTask> byKey(PlannedTimeline t) {
		return t.tasks().stream().collect(Collectors.toMap(PlannedTask::key, p -> p));
	}

	@Test
	void producesTheFiveTaskDiamondAndTheGraphIsAnAcyclicDag() {
		PlannedTimeline plan = generator.plan("Jaipur", TravelMode.TRAIN, AccommodationTier.STANDARD, DEPARTURE, TODAY);
		assertThat(plan.tasks()).extracting(PlannedTask::key).containsExactly("T1", "T2", "T3", "T4", "T5");
		assertThat(plan.edges()).hasSize(5);

		// the real graph service rejects cycles and yields a topological order
		List<TaskNode> nodes = plan.tasks().stream().map(p -> new TaskNode(Long.parseLong(p.key().substring(1)), p.title(),
				p.priority(), TaskStatus.PENDING, p.deadline(), p.leadDays(), BigDecimal.ZERO, p.mandatory())).toList();
		List<DependencyEdge> edges = plan.edges().stream()
				.map(e -> new DependencyEdge(Long.parseLong(e[0].substring(1)), Long.parseLong(e[1].substring(1)))).toList();
		TaskGraph graph = new TaskDependencyGraphService().build(nodes, edges);
		assertThat(graph.order()).containsExactly(1L, 2L, 3L, 4L, 5L);
	}

	@Test
	void whenCreatedEarlyEveryDependentFitsAfterItsPrerequisiteAndBeforeDeparture() {
		for (TravelMode mode : TravelMode.values()) {
			for (AccommodationTier tier : AccommodationTier.values()) {
				PlannedTimeline plan = generator.plan("Goa", mode, tier, DEPARTURE, TODAY);
				Map<String, PlannedTask> t = byKey(plan);
				for (String[] e : plan.edges()) {
					PlannedTask pre = t.get(e[0]);
					PlannedTask dep = t.get(e[1]);
					assertThat(dep.deadline()).as("%s %s %s->%s", mode, tier, e[0], e[1])
							.isAfterOrEqualTo(pre.deadline().plusDays(dep.leadDays()));
				}
				assertThat(plan.tasks()).allSatisfy(p -> {
					assertThat(p.deadline()).isBefore(DEPARTURE);
					assertThat(p.deadline()).isAfterOrEqualTo(TODAY);
					assertThat(p.leadDays()).isBetween(1, 10);
					assertThat(p.mandatory()).isTrue();
				});
			}
		}
	}

	@Test
	void isTailoredToTravelModeAccommodationAndPermitHeuristics() {
		Map<String, PlannedTask> flightHostel = byKey(generator.plan("Goa", TravelMode.FLIGHT, AccommodationTier.HOSTEL, DEPARTURE, TODAY));
		assertThat(flightHostel.get("T2").title()).startsWith("Book flights");
		assertThat(flightHostel.get("T3").title()).contains("hostel");

		Map<String, PlannedTask> trainLuxury = byKey(generator.plan("Goa", TravelMode.TRAIN, AccommodationTier.LUXURY, DEPARTURE, TODAY));
		assertThat(trainLuxury.get("T2").title()).contains("IRCTC");
		assertThat(trainLuxury.get("T2").description()).contains("60 days");
		assertThat(trainLuxury.get("T3").title()).contains("premium");

		PlannedTask plain = byKey(generator.plan("Goa", TravelMode.BUS, AccommodationTier.BUDGET, DEPARTURE, TODAY)).get("T1");
		PlannedTask permit = byKey(generator.plan("Leh-Ladakh", TravelMode.BUS, AccommodationTier.BUDGET, DEPARTURE, TODAY)).get("T1");
		assertThat(plain.title()).doesNotContain("permit");
		assertThat(permit.title()).contains("permits");
		assertThat(permit.leadDays()).isGreaterThan(plain.leadDays());
		assertThat(permit.deadline()).isBefore(plain.deadline());
		assertThat(StarterTaskTimelineGenerator.needsPermitCheck("Spiti Valley")).isTrue();
		assertThat(StarterTaskTimelineGenerator.needsPermitCheck("Havelock Island, Andaman")).isTrue();
		assertThat(StarterTaskTimelineGenerator.needsPermitCheck("Munnar")).isFalse();
	}

	@Test
	void priorityDeterminesWhichTasksNeedVerification() {
		Map<String, PlannedTask> t = byKey(generator.plan("Goa", TravelMode.FLIGHT, AccommodationTier.STANDARD, DEPARTURE, TODAY));
		assertThat(t.get("T1").priority()).isEqualTo(TaskPriority.CRITICAL);
		assertThat(t.get("T2").priority()).isEqualTo(TaskPriority.CRITICAL);
		assertThat(t.get("T3").priority()).isEqualTo(TaskPriority.HIGH);
		assertThat(t.get("T4").priority()).isEqualTo(TaskPriority.HIGH);
		assertThat(t.get("T5").priority()).isEqualTo(TaskPriority.MEDIUM);
	}

	@Test
	void lateTripsAreClampedToTodayAndBeforeDepartureNeverIntoThePast() {
		LocalDate departure = TODAY.plusDays(3);
		PlannedTimeline plan = generator.plan("Goa", TravelMode.TRAIN, AccommodationTier.STANDARD, departure, TODAY);
		assertThat(plan.tasks()).allSatisfy(p -> {
			assertThat(p.deadline()).isAfterOrEqualTo(TODAY);
			assertThat(p.deadline()).isBefore(departure);
		});
		// the chain can no longer fit; the generator does not hide that (DTRR reports it as infeasible)
		assertThat(byKey(plan).get("T1").deadline()).isEqualTo(TODAY);
	}
}
