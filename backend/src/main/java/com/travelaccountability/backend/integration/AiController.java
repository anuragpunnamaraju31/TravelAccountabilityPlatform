package com.travelaccountability.backend.integration;

import com.travelaccountability.backend.integration.AiDtos.AnswerResult;
import com.travelaccountability.backend.integration.AiDtos.AskRequest;
import com.travelaccountability.backend.integration.AiDtos.ReadinessExplanationResponse;
import com.travelaccountability.backend.integration.AiDtos.RecommendDestinationsRequest;
import com.travelaccountability.backend.integration.AiDtos.RecommendationResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** AI-assisted, advisory endpoints. All require authentication (see SecurityConfig). */
@RestController
public class AiController {

	private final AiService ai;

	public AiController(AiService ai) {
		this.ai = ai;
	}

	@PostMapping("/api/v1/ai/recommend-destinations")
	public RecommendationResult recommend(@Valid @RequestBody RecommendDestinationsRequest request) {
		return ai.recommend(request.query());
	}

	@PostMapping("/api/v1/ai/ask")
	public AnswerResult ask(@Valid @RequestBody AskRequest request) {
		return ai.ask(request.question());
	}

	@GetMapping("/api/v1/trips/{tripId}/ai/explain-readiness")
	public ReadinessExplanationResponse explainReadiness(@PathVariable long tripId) {
		return ai.explainReadiness(tripId);
	}
}
