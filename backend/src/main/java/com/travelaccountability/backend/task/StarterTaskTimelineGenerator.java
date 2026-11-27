package com.travelaccountability.backend.task;

import com.travelaccountability.backend.trip.AccommodationTier;
import com.travelaccountability.backend.trip.TravelMode;
import com.travelaccountability.backend.trip.Trip;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Deterministic starter checklist for a new trip: a small dependency-linked task graph (a diamond)
 * tailored to the travel mode, accommodation tier, destination permit heuristics and departure date.
 *
 * <pre>
 *   T1 ID / permit check --> T2 main intercity booking --> T3 accommodation --\
 *                                                      \-> T4 insurance ------> T5 local transit + packing
 * </pre>
 *
 * <p>Deadlines are computed backwards from departure. Each task has an offset (days before departure);
 * a dependent's offset is then capped so that {@code deadline(dependent) >= deadline(prerequisite) + lead(dependent)},
 * which makes the nominal plan feasible. Deadlines are then clamped to today (never created in the past) and
 * to the day before departure; if the trip is created too late for the chain to fit, the DTRR engine reports it
 * as infeasible instead of the generator hiding the problem.
 *
 * <p>All values are planning heuristics (not guarantees): booking windows, permit requirements and lead times must be
 * checked with official sources (IRCTC, airlines, state tourism portals). No AI is involved.
 */
@Service
public class StarterTaskTimelineGenerator {

	/** Destinations where a protected-area / inner-line / border-area permit is commonly needed; verify officially. */
	static final List<String> PERMIT_KEYWORDS = List.of("leh", "ladakh", "spiti", "lahaul", "andaman", "havelock", "kutch");

	private final TaskRepository tasks;
	private final TaskDependencyRepository dependencies;
	private final Clock clock;

	public StarterTaskTimelineGenerator(TaskRepository tasks, TaskDependencyRepository dependencies, Clock clock) {
		this.tasks = tasks;
		this.dependencies = dependencies;
		this.clock = clock;
	}

	/** A planned task before persistence; exposed for unit tests of the pure planning step. */
	public record PlannedTask(String key, String title, String description, String taskType, TaskPriority priority,
			LocalDate deadline, int leadDays, boolean mandatory) {
	}

	public record PlannedTimeline(List<PlannedTask> tasks, List<String[]> edges) {
	}

	/** Creates and persists the starter tasks and their dependencies for {@code trip}. */
	public List<Task> generate(Trip trip) {
		PlannedTimeline plan = plan(trip.getDestinationName(), trip.getTravelMode(), trip.getAccommodationTier(),
				trip.getStartDate(), LocalDate.now(clock));
		java.util.Map<String, Task> byKey = new java.util.LinkedHashMap<>();
		for (PlannedTask p : plan.tasks()) {
			Task task = new Task(trip, p.title(), p.taskType(), p.priority(), p.deadline());
			task.setDescription(p.description());
			task.setEstimatedLeadDays(p.leadDays());
			task.setMandatory(p.mandatory());
			byKey.put(p.key(), tasks.save(task));
		}
		for (String[] edge : plan.edges()) {
			dependencies.save(new TaskDependency(trip, byKey.get(edge[0]), byKey.get(edge[1])));
		}
		return List.copyOf(byKey.values());
	}

	/** Pure planning step: no I/O, fully determined by its arguments. */
	public PlannedTimeline plan(String destination, TravelMode mode, AccommodationTier tier, LocalDate departure,
			LocalDate today) {
		boolean permit = needsPermitCheck(destination);

		// base offsets (days before departure) and lead times per task
		int o1 = permit ? 40 : 30;
		int l1 = permit ? 10 : 5;
		int o2;
		int l2;
		String t2Title;
		String t2Desc;
		switch (mode) {
			case FLIGHT -> {
				o2 = 21;
				l2 = 1;
				t2Title = "Book flights to " + destination;
				t2Desc = "Book return flights with the exact names on the ID used by every traveller. Compare fares across airline sites and fare aggregators. Save the PNR / e-ticket as your verification reference.";
			}
			case TRAIN -> {
				o2 = 28;
				l2 = 1;
				t2Title = "Book train tickets (IRCTC) to " + destination;
				t2Desc = "Reservations typically open about 60 days ahead (check IRCTC); for popular routes book on opening day, and know the waitlist / Tatkal rules. Save the PNR as your verification reference.";
			}
			case BUS -> {
				o2 = 14;
				l2 = 1;
				t2Title = "Book intercity bus tickets to " + destination;
				t2Desc = "Book seats on a state transport or private operator with a clear cancellation policy; note the boarding point. Save the ticket / booking id as your verification reference.";
			}
			case CAR -> {
				o2 = 10;
				l2 = 3;
				t2Title = "Arrange road transport for " + destination;
				t2Desc = "Confirm your own vehicle's papers (RC, insurance, PUC) or book a self-drive / cab with a driver; plan fuel, tolls (FASTag) and overnight halts on long legs. Note the booking or vehicle check reference.";
			}
			default -> {
				o2 = 28;
				l2 = 2;
				t2Title = "Book the main intercity legs to " + destination;
				t2Desc = "Book each long leg of your multi-mode journey (train, flight, bus) and make sure connections leave enough buffer. Save the PNR / booking ids as your verification reference.";
			}
		}
		int o3;
		int l3;
		String t3Title;
		switch (tier) {
			case HOSTEL -> {
				o3 = 14;
				l3 = 1;
				t3Title = "Confirm hostel / dorm beds in " + destination;
			}
			case BUDGET -> {
				o3 = 14;
				l3 = 1;
				t3Title = "Confirm budget stay in " + destination;
			}
			case STANDARD -> {
				o3 = 18;
				l3 = 2;
				t3Title = "Confirm hotel booking in " + destination;
			}
			default -> {
				o3 = 25;
				l3 = 3;
				t3Title = "Confirm premium stay in " + destination + " with cancellation terms";
			}
		}
		int o4 = 10;
		int o5 = 2;

		// cap dependents so the nominal chain fits: offset(dep) <= offset(pre) - lead(dep)
		o3 = Math.min(o3, o2 - l3);
		o4 = Math.min(o4, o2 - 1);
		o5 = Math.min(o5, Math.min(o3, o4) - 1);
		o5 = Math.max(o5, 1);

		List<PlannedTask> out = new ArrayList<>();
		out.add(new PlannedTask("T1",
				permit ? "Verify government ID and destination permits" : "Verify government photo ID for all travellers",
				permit
						? "Every traveller needs valid government photo ID. This destination commonly needs a protected-area / inner-line style permit - check the official state portal for rules, fees and processing time, and keep the application or permit number as your verification reference."
						: "Check that every traveller has a valid government photo ID (Aadhaar, passport, driving licence or voter ID) that matches the travel bookings; renew or replace anything expiring. Note the ID type checked as your verification reference.",
				"DOCUMENT", TaskPriority.CRITICAL, deadline(departure, today, o1), l1, true));
		out.add(new PlannedTask("T2", t2Title, t2Desc, "BOOKING", TaskPriority.CRITICAL,
				deadline(departure, today, o2), l2, true));
		out.add(new PlannedTask("T3", t3Title,
				"Book and confirm where you will stay, and keep the confirmation. Check check-in time, cancellation terms and distance from the arrival point. Save the booking id as your verification reference.",
				"BOOKING", TaskPriority.HIGH, deadline(departure, today, o3), l3, true));
		out.add(new PlannedTask("T4", "Buy travel insurance and set an emergency buffer",
				"Buy a travel / health policy suited to the destination and activities, and keep the policy number as your verification reference. Keep an emergency cash buffer reachable through UPI and one card.",
				"FINANCE", TaskPriority.HIGH, deadline(departure, today, o4), 1, true));
		out.add(new PlannedTask("T5", "Plan local transit and finish packing",
				"Decide how you will move around locally (cab apps, local buses, rentals), download offline maps and tickets, and pack using a checklist for the season and activities.",
				"PACKING", TaskPriority.MEDIUM, deadline(departure, today, o5), 1, true));

		List<String[]> edges = List.of(new String[] { "T1", "T2" }, new String[] { "T2", "T3" },
				new String[] { "T2", "T4" }, new String[] { "T3", "T5" }, new String[] { "T4", "T5" });
		return new PlannedTimeline(List.copyOf(out), edges);
	}

	static boolean needsPermitCheck(String destination) {
		String d = destination == null ? "" : destination.toLowerCase(Locale.ROOT);
		return PERMIT_KEYWORDS.stream().anyMatch(d::contains);
	}

	/** departure minus offset, but never before today and never later than the day before departure. */
	private static LocalDate deadline(LocalDate departure, LocalDate today, int offsetDays) {
		LocalDate latest = departure.minusDays(1);
		LocalDate candidate = departure.minusDays(offsetDays);
		if (candidate.isBefore(today)) {
			candidate = today;
		}
		return candidate.isAfter(latest) ? latest : candidate;
	}
}
