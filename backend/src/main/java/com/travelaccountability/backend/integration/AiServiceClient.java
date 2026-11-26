package com.travelaccountability.backend.integration;

import com.travelaccountability.backend.integration.AiDtos.AnswerResult;
import com.travelaccountability.backend.integration.AiDtos.ExplanationResult;
import com.travelaccountability.backend.integration.AiDtos.ReadinessSnapshot;
import com.travelaccountability.backend.integration.AiDtos.RecommendationResult;
import tools.jackson.databind.JsonNode;

/** Port to the FastAPI AI service. Every method either returns a validated result or throws. */
public interface AiServiceClient {

	/**
	 * @param preferences stored travel preferences of the user, or null
	 * @throws AiServiceUnavailableException on any failure
	 */
	RecommendationResult recommend(String query, JsonNode preferences);

	AnswerResult ask(String question);

	ExplanationResult explainReadiness(ReadinessSnapshot snapshot);
}
