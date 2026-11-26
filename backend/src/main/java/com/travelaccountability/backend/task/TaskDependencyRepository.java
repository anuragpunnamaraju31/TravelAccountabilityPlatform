package com.travelaccountability.backend.task;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskDependencyRepository extends JpaRepository<TaskDependency, Long> {

	List<TaskDependency> findByTripId(Long tripId);
}
