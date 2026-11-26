package com.travelaccountability.backend.budget;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetItemRepository extends JpaRepository<BudgetItem, Long> {

	List<BudgetItem> findByTripId(Long tripId);

	Optional<BudgetItem> findByIdAndTripId(Long id, Long tripId);
}
