package com.travelaccountability.backend.trip;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripRepository extends JpaRepository<Trip, Long> {

	List<Trip> findByUserId(Long userId);
}
