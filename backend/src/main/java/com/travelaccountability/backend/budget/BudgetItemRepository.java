package com.travelaccountability.backend.budget;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetItemRepository extends JpaRepository<BudgetItem, Long> {

	List<BudgetItem> findByTripId(Long tripId);
}
