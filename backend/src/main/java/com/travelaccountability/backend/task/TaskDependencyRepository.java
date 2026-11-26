package com.travelaccountability.backend.task;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskDependencyRepository extends JpaRepository<TaskDependency, Long> {

	List<TaskDependency> findByTripId(Long tripId);

	Optional<TaskDependency> findByIdAndTripId(Long id, Long tripId);

	boolean existsByPrerequisiteTaskIdAndDependentTaskId(Long prerequisiteTaskId, Long dependentTaskId);
}
