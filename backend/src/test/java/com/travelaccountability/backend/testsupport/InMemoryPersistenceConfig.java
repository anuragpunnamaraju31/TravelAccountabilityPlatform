package com.travelaccountability.backend.testsupport;

import com.travelaccountability.backend.budget.BudgetItemRepository;
import com.travelaccountability.backend.feedback.TripFeedbackRepository;
import com.travelaccountability.backend.notification.NotificationRepository;
import com.travelaccountability.backend.task.TaskDependencyRepository;
import com.travelaccountability.backend.task.TaskRepository;
import com.travelaccountability.backend.trip.TripRepository;
import com.travelaccountability.backend.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * Replaces the JPA layer for API tests (the database auto-configurations are excluded in
 * {@link ApiTestBase}), and pins the clock to {@link Fixtures#TODAY} so results are reproducible.
 */
@TestConfiguration
public class InMemoryPersistenceConfig {

	@Bean UserRepository userRepository() { return InMemoryRepository.create(UserRepository.class); }
	@Bean TripRepository tripRepository() { return InMemoryRepository.create(TripRepository.class); }
	@Bean BudgetItemRepository budgetItemRepository() { return InMemoryRepository.create(BudgetItemRepository.class); }
	@Bean TaskRepository taskRepository() { return InMemoryRepository.create(TaskRepository.class); }
	@Bean TaskDependencyRepository taskDependencyRepository() { return InMemoryRepository.create(TaskDependencyRepository.class); }
	@Bean NotificationRepository notificationRepository() { return InMemoryRepository.create(NotificationRepository.class); }
	@Bean TripFeedbackRepository tripFeedbackRepository() { return InMemoryRepository.create(TripFeedbackRepository.class); }

	/** No-op: lets {@code @Transactional} resolve a manager although JPA is excluded. */
	@Bean
	PlatformTransactionManager transactionManager() {
		return new PlatformTransactionManager() {
			@Override
			public TransactionStatus getTransaction(TransactionDefinition definition) {
				return new SimpleTransactionStatus();
			}

			@Override
			public void commit(TransactionStatus status) {
			}

			@Override
			public void rollback(TransactionStatus status) {
			}
		};
	}

	@Bean
	@Primary
	Clock fixedClock() {
		return Clock.fixed(Instant.parse("2026-03-01T09:00:00Z"), ZoneOffset.UTC);
	}
}
