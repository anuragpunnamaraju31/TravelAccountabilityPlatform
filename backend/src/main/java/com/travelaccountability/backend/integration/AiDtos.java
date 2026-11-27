package com.travelaccountability.backend.integration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * Contract with the FastAPI service. The client maps these records to and from snake_case JSON; the
 * public REST API returns them in the application's normal camelCase. AI output is advisory only:
 * nothing here is ever written to the database.
 */
public final class AiDtos {

	private AiDtos() {
	}

	// ------------------------------------------------------------------ public API requests

	public record RecommendDestinationsRequest(@NotBlank @Size(max = 2000) String query) {
	}

	public record AskRequest(@NotBlank @Size(min = 3, max = 500) String question) {
	}

	// ------------------------------------------------------------------ recommendations

	/** Sent to FastAPI: the traveller's request plus the stored profile preferences (may be null). */
	public record RecommendPayload(String query, JsonNode preferences) {
	}

	public record TravelContext(Integer durationDays, Integer travelers, String party, String budgetTier,
			List<String> interests, String energyLevel, String crowdPreference, String season, String scope,
			String extractionMethod) {
	}

	public record FactorScore(String name, double score, double weight, double contribution, boolean applied,
			String detail) {
	}

	/**
	 * Destination card. {@code state}, coordinates, {@code imageUrl}, {@code nearestHub}, {@code budgetTier} and
	 * {@code idealDurationDays} are passed through unchanged from the AI service for the map and photo UI; they are
	 * display data only and never feed a calculation.
	 */
	public record Recommendation(int rank, String destinationId, String name, String country, String region,
			String state, Double latitude, Double longitude, String imageUrl, String nearestHub, String budgetTier,
			List<Integer> idealDurationDays, double score, Double semanticSimilarity, List<FactorScore> factors,
			String explanation, List<String> highlights, String visaAndPrepNotes) {
	}

	public record RecommendationResult(TravelContext context, int shortlistSize,
			List<Recommendation> recommendations, String generatedBy) {
	}

	// ------------------------------------------------------------------ RAG

	public record AskPayload(String question) {
	}

	public record Source(String id, String title, String source, String kind, double score, String excerpt) {
	}

	public record AnswerResult(String answer, boolean grounded, boolean refused, double topSimilarity,
			double termCoverage, List<Source> sources, String generatedBy) {
	}

	// ------------------------------------------------------------------ readiness explanation

	public record SnapshotFactor(String name, double score, Double weight) {
	}

	public record SnapshotTask(String title, String status, String reason) {
	}

	public record SnapshotAction(String type, String description) {
	}

	/** Read-only snapshot of a report that Spring Boot has already computed deterministically. */
	public record ReadinessSnapshot(double score, String band, boolean atRisk, Long daysToDeparture,
			BigDecimal budgetShortfall, String currencyCode, List<SnapshotFactor> factors,
			List<SnapshotTask> criticalTasks, List<SnapshotAction> recoveryActions) {
	}

	public record ExplanationResult(String explanation, List<String> keyRisks, List<String> nextSteps,
			String generatedBy) {
	}

	/** Response of {@code GET /api/v1/trips/{id}/ai/explain-readiness}. */
	public record ReadinessExplanationResponse(long tripId, double readinessScore, String band, boolean atRisk,
			String explanation, List<String> keyRisks, List<String> nextSteps, String source, String generatedBy,
			boolean aiAvailable) {
	}
}
