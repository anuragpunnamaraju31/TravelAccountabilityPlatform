package com.travelaccountability.backend.task;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskRepository extends JpaRepository<Task, Long> {

	List<Task> findByTripIdOrderByDeadlineAscIdAsc(Long tripId);

	Optional<Task> findByIdAndTripId(Long id, Long tripId);
}
