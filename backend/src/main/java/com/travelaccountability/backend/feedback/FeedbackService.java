package com.travelaccountability.backend.feedback;

import com.travelaccountability.backend.common.ApiException;
import com.travelaccountability.backend.security.CurrentUser;
import com.travelaccountability.backend.trip.Trip;
import com.travelaccountability.backend.trip.TripAccessService;
import com.travelaccountability.backend.trip.TripStatus;
import com.travelaccountability.backend.user.UserRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedbackService {

	public record FeedbackRequest(@NotNull @Min(1) @Max(5) Integer readinessAccuracyRating,
			@NotNull @Min(1) @Max(5) Integer usefulnessRating, @Size(max = 5000) String comments) {
	}

	public record FeedbackResponse(long id, long tripId, int readinessAccuracyRating, int usefulnessRating,
			String comments, Instant createdAt) {

		static FeedbackResponse of(TripFeedback f) {
			return new FeedbackResponse(f.getId(), f.getTrip().getId(), f.getReadinessAccuracyRating(),
					f.getUsefulnessRating(), f.getComments(), f.getCreatedAt());
		}
	}

	private final TripAccessService access;
	private final TripFeedbackRepository feedback;
	private final UserRepository users;

	public FeedbackService(TripAccessService access, TripFeedbackRepository feedback, UserRepository users) {
		this.access = access;
		this.feedback = feedback;
		this.users = users;
	}

	@Transactional
	public FeedbackResponse submit(long tripId, FeedbackRequest r) {
		Trip trip = access.requireOwned(tripId);
		if (trip.getStatus() != TripStatus.COMPLETED) {
			throw ApiException.conflict("TRIP_NOT_COMPLETED", "Feedback can only be given once the trip is COMPLETED.");
		}
		if (feedback.findByTripId(trip.getId()).isPresent()) {
			throw ApiException.conflict("FEEDBACK_EXISTS", "Feedback was already submitted for this trip.");
		}
		var user = users.findById(CurrentUser.id())
				.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found."));
		return FeedbackResponse.of(feedback.save(new TripFeedback(trip, user, r.readinessAccuracyRating(),
				r.usefulnessRating(), r.comments())));
	}

	@Transactional(readOnly = true)
	public FeedbackResponse get(long tripId) {
		Trip trip = access.requireOwned(tripId);
		return feedback.findByTripId(trip.getId()).map(FeedbackResponse::of)
				.orElseThrow(() -> ApiException.notFound("FEEDBACK_NOT_FOUND", "No feedback for this trip yet."));
	}
}
