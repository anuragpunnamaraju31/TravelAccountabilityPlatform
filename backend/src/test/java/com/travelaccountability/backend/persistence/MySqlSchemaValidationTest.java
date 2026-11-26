package com.travelaccountability.backend.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelaccountability.backend.budget.BudgetCategory;
import com.travelaccountability.backend.budget.BudgetItem;
import com.travelaccountability.backend.budget.BudgetItemRepository;
import com.travelaccountability.backend.budget.BudgetTier;
import com.travelaccountability.backend.feedback.TripFeedback;
import com.travelaccountability.backend.feedback.TripFeedbackRepository;
import com.travelaccountability.backend.notification.Notification;
import com.travelaccountability.backend.notification.NotificationChannel;
import com.travelaccountability.backend.notification.NotificationRepository;
import com.travelaccountability.backend.task.Task;
import com.travelaccountability.backend.task.TaskDependency;
import com.travelaccountability.backend.task.TaskDependencyRepository;
import com.travelaccountability.backend.task.TaskPriority;
import com.travelaccountability.backend.task.TaskRepository;
import com.travelaccountability.backend.trip.AccommodationTier;
import com.travelaccountability.backend.trip.TravelMode;
import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.trip.TripRepository;
import com.travelaccountability.backend.user.User;
import com.travelaccountability.backend.user.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Runs Flyway V1-V3 against a REAL MySQL and boots Hibernate with ddl-auto=validate, proving the
 * entities match the migration. It needs a disposable database, so it only runs when DB_URL is set
 * (together with DB_USERNAME and DB_PASSWORD, as for the application itself). Without those it is
 * skipped, which is what happens in a plain {@code ./mvnw test}.
 *
 * WARNING: it writes rows (one user/trip graph with a random e-mail). Use a throwaway schema.
 */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
@SpringBootTest(properties = "app.jwt.secret=test-only-secret-never-use-outside-tests-0123456789")
class MySqlSchemaValidationTest {

	@Autowired UserRepository users;
	@Autowired TripRepository trips;
	@Autowired BudgetItemRepository budgetItems;
	@Autowired TaskRepository tasks;
	@Autowired TaskDependencyRepository dependencies;
	@Autowired NotificationRepository notifications;
	@Autowired TripFeedbackRepository feedback;

	@Test
	void entitiesMatchMigrationAndRoundTrip() {
		User user = users.save(new User(UUID.randomUUID() + "@example.test", "x".repeat(60), "Schema Test"));
		Trip trip = new Trip(user, "Test trip", "Lisbon", LocalDate.of(2027, 5, 1), LocalDate.of(2027, 5, 8), 2,
				TravelMode.FLIGHT, AccommodationTier.STANDARD, BudgetTier.RECOMMENDED);
		trip.setTotalBudgetCap(new BigDecimal("2500.00"));
		trip.setCurrencyCode("EUR");
		trip = trips.save(trip);
		budgetItems.save(new BudgetItem(trip, BudgetCategory.EMERGENCY_RESERVE, new BigDecimal("200.00")));
		Task a = tasks.save(new Task(trip, "A", "DOCUMENT", TaskPriority.HIGH, LocalDate.of(2027, 4, 1)));
		Task b = tasks.save(new Task(trip, "B", "DOCUMENT", TaskPriority.LOW, LocalDate.of(2027, 4, 10)));
		dependencies.save(new TaskDependency(trip, a, b));

		notifications.save(new Notification(user, trip, NotificationChannel.EMAIL, "subject", "body",
				java.time.Instant.now()));
		feedback.save(new TripFeedback(trip, user, 4, 5, "ok"));

		assertThat(trips.findByIdAndUserId(trip.getId(), user.getId())).isPresent();
		assertThat(trips.findByIdAndUserId(trip.getId(), user.getId() + 1)).isEmpty();
		assertThat(notifications.findByUserId(user.getId())).hasSize(1);
		assertThat(feedback.findByTripId(trip.getId())).isPresent();
		assertThat(trips.findByUserId(user.getId())).hasSize(1);
		assertThat(tasks.findByTripIdOrderByDeadlineAscIdAsc(trip.getId())).extracting(Task::getTitle)
				.containsExactly("A", "B");
		assertThat(dependencies.findByTripId(trip.getId())).singleElement()
				.satisfies(d -> assertThat(d.toEdge().prerequisiteId()).isEqualTo(a.getId()));

		trips.deleteById(trip.getId()); // ON DELETE CASCADE removes items, tasks and dependencies
		assertThat(tasks.findByTripIdOrderByDeadlineAscIdAsc(trip.getId())).isEmpty();
		users.deleteById(user.getId());
	}
}
