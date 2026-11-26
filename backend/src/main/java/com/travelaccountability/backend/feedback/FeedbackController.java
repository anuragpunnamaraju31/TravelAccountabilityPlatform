package com.travelaccountability.backend.feedback;

import com.travelaccountability.backend.feedback.FeedbackService.FeedbackRequest;
import com.travelaccountability.backend.feedback.FeedbackService.FeedbackResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/feedback")
public class FeedbackController {

	private final FeedbackService service;

	public FeedbackController(FeedbackService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public FeedbackResponse submit(@PathVariable long tripId, @Valid @RequestBody FeedbackRequest request) {
		return service.submit(tripId, request);
	}

	@GetMapping
	public FeedbackResponse get(@PathVariable long tripId) {
		return service.get(tripId);
	}
}
