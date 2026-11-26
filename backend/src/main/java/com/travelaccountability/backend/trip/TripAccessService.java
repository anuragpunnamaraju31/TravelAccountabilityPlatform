package com.travelaccountability.backend.trip;

import com.travelaccountability.backend.common.ApiException;
import com.travelaccountability.backend.security.CurrentUser;
import org.springframework.stereotype.Service;

/**
 * Single choke point for trip authorization. Every service that touches a trip, or anything below it
 * (tasks, dependencies, budget items, reports, feedback), obtains the trip here. Another user's trip
 * is reported as 404 so its existence is not revealed.
 */
@Service
public class TripAccessService {

	private final TripRepository trips;

	public TripAccessService(TripRepository trips) {
		this.trips = trips;
	}

	public Trip requireOwned(long tripId) {
		return trips.findByIdAndUserId(tripId, CurrentUser.id())
				.orElseThrow(() -> ApiException.notFound("TRIP_NOT_FOUND", "Trip not found."));
	}
}
