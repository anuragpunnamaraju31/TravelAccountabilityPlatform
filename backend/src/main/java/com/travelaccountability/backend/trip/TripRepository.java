package com.travelaccountability.backend.trip;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripRepository extends JpaRepository<Trip, Long> {

	List<Trip> findByUserId(Long userId);

	/** Ownership-scoped lookup: empty both when the trip does not exist and when it belongs to someone else. */
	Optional<Trip> findByIdAndUserId(Long id, Long userId);
}
