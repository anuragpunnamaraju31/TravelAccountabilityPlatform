package com.travelaccountability.backend.integration;

import com.travelaccountability.backend.integration.AiDtos.AnswerResult;
import com.travelaccountability.backend.integration.AiDtos.AskPayload;
import com.travelaccountability.backend.integration.AiDtos.ExplanationResult;
import com.travelaccountability.backend.integration.AiDtos.ReadinessSnapshot;
import com.travelaccountability.backend.integration.AiDtos.RecommendPayload;
import com.travelaccountability.backend.integration.AiDtos.Recommendation;
import com.travelaccountability.backend.integration.AiDtos.RecommendationResult;
import java.time.Duration;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link AiServiceClient} over Spring's {@link RestClient}. Strict timeouts (connect 2s, read 10s by
 * default), optional shared-secret header, and no logging of request or response content.
 */
@Component
public class HttpAiServiceClient implements AiServiceClient {

	private static final Logger log = LoggerFactory.getLogger(HttpAiServiceClient.class);
	static final String TOKEN_HEADER = "X-Internal-Token";

	/** snake_case on the wire; unknown response fields are ignored so the AI service can evolve. */
	private final JsonMapper mapper = JsonMapper.builder()
			.propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
			.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
	private final RestClient client;

	public HttpAiServiceClient(@Value("${app.ai.service-url}") String baseUrl,
			@Value("${app.ai.internal-token:}") String internalToken,
			@Value("${app.ai.connect-timeout-ms:2000}") long connectTimeoutMs,
			@Value("${app.ai.read-timeout-ms:10000}") long readTimeoutMs) {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
		factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
		RestClient.Builder builder = RestClient.builder().baseUrl(baseUrl).requestFactory(factory);
		if (StringUtils.hasText(internalToken)) {
			builder.defaultHeader(TOKEN_HEADER, internalToken);
		}
		this.client = builder.build();
	}

	@Override
	public RecommendationResult recommend(String query, JsonNode preferences) {
		return post("/ai/recommend", new RecommendPayload(query, preferences), RecommendationResult.class,
				HttpAiServiceClient::validate);
	}

	@Override
	public AnswerResult ask(String question) {
		return post("/ai/rag/ask", new AskPayload(question), AnswerResult.class, r -> {
			require(r.answer() != null && !r.answer().isBlank() && r.sources() != null, "answer");
			require(!r.grounded() || !r.sources().isEmpty(), "grounded answer without sources");
			return r;
		});
	}

	@Override
	public ExplanationResult explainReadiness(ReadinessSnapshot snapshot) {
		return post("/ai/explain-readiness", snapshot, ExplanationResult.class, r -> {
			require(r.explanation() != null && !r.explanation().isBlank(), "explanation");
			return new ExplanationResult(r.explanation(), orEmpty(r.keyRisks()), orEmpty(r.nextSteps()),
					r.generatedBy());
		});
	}

	// ------------------------------------------------------------------ plumbing

	private <T> T post(String path, Object payload, Class<T> type, Function<T, T> validator) {
		String body;
		try {
			body = client.post().uri(path).contentType(MediaType.APPLICATION_JSON)
					.body(mapper.writeValueAsString(payload)).retrieve().body(String.class);
		}
		catch (RestClientResponseException e) { // 4xx / 5xx
			log.warn("AI service {} returned HTTP {}", path, e.getStatusCode().value());
			throw new AiServiceUnavailableException("AI service returned HTTP " + e.getStatusCode().value());
		}
		catch (RestClientException | JacksonException e) { // refused, timeout, I/O
			log.warn("AI service {} unreachable: {}", path, e.getClass().getSimpleName());
			throw new AiServiceUnavailableException("AI service unreachable", e);
		}
		try {
			T parsed = mapper.readValue(body, type);
			require(parsed != null, "empty body");
			return validator.apply(parsed);
		}
		catch (JacksonException | IllegalArgumentException | NullPointerException e) {
			log.warn("AI service {} returned an invalid response: {}", path, e.getClass().getSimpleName());
			throw new AiServiceUnavailableException("AI service returned an invalid response", e);
		}
	}

	private static RecommendationResult validate(RecommendationResult r) {
		require(r.recommendations() != null && r.recommendations().size() <= 3, "recommendations");
		for (Recommendation rec : r.recommendations()) {
			require(rec.destinationId() != null && rec.name() != null && rec.factors() != null
					&& rec.score() >= 0 && rec.score() <= 100, "recommendation");
		}
		return r;
	}

	private static <E> java.util.List<E> orEmpty(java.util.List<E> list) {
		return list == null ? java.util.List.of() : list;
	}

	private static void require(boolean ok, String what) {
		if (!ok) {
			throw new IllegalArgumentException("invalid " + what);
		}
	}
}
