package com.travelaccountability.backend.trip;

import com.travelaccountability.backend.trip.TripDtos.CreateTripRequest;
import com.travelaccountability.backend.trip.TripDtos.TripResponse;
import com.travelaccountability.backend.trip.TripDtos.UpdateStatusRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips")
public class TripController {

	private final TripService service;

	public TripController(TripService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public TripResponse create(@Valid @RequestBody CreateTripRequest request) {
		return service.create(request);
	}

	@GetMapping
	public List<TripResponse> list() {
		return service.list();
	}

	@GetMapping("/{tripId}")
	public TripResponse get(@PathVariable long tripId) {
		return service.get(tripId);
	}

	@PatchMapping("/{tripId}/status")
	public TripResponse updateStatus(@PathVariable long tripId, @Valid @RequestBody UpdateStatusRequest request) {
		return service.updateStatus(tripId, request.status());
	}
}
