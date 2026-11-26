package com.travelaccountability.backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelaccountability.backend.integration.AiDtos.ReadinessSnapshot;
import com.travelaccountability.backend.integration.FakeAiServer.Reply;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Wire-level behaviour of the adapter against a fake FastAPI on a real socket. */
class HttpAiServiceClientTest {

	private FakeAiServer server;

	@BeforeEach
	void start() throws IOException {
		server = new FakeAiServer();
	}

	@AfterEach
	void stop() {
		server.close();
	}

	private HttpAiServiceClient client(String token) {
		return new HttpAiServiceClient(server.url(), token, 500, 1000);
	}

	@Test
	void validRecommendationsAreParsedFromSnakeCaseAndUnknownFieldsIgnored() {
		server.reply("/ai/recommend", Reply.ok(FakeAiServer.RECOMMEND_OK));

		var result = client("").recommend("peaceful trip", null);

		assertThat(result.recommendations()).hasSize(2);
		assertThat(result.recommendations().get(0).destinationId()).isEqualTo("rishikesh");
		assertThat(result.recommendations().get(0).factors().get(0).contribution()).isEqualTo(40.0);
		assertThat(result.recommendations().get(1).semanticSimilarity()).isNull();
		assertThat(result.context().budgetTier()).isEqualTo("MINIMUM");
		assertThat(result.shortlistSize()).isEqualTo(8);
		assertThat(server.received("/ai/recommend").body()).contains("\"query\":\"peaceful trip\"");
	}

	@Test
	void internalTokenIsSentOnlyWhenConfigured() {
		server.reply("/ai/rag/ask", Reply.ok(FakeAiServer.ASK_OK));

		client("shared-secret").ask("When to buy insurance?");
		assertThat(server.received("/ai/rag/ask").internalToken()).isEqualTo("shared-secret");

		client("").ask("When to buy insurance?");
		assertThat(server.received("/ai/rag/ask").internalToken()).isNull();
	}

	@Test
	void refusedAnswersPassThroughUnchanged() {
		server.reply("/ai/rag/ask", Reply.ok(FakeAiServer.ASK_REFUSED));

		var answer = client("").ask("stock price of Apple?");

		assertThat(answer.refused()).isTrue();
		assertThat(answer.grounded()).isFalse();
		assertThat(answer.sources()).isEmpty();
	}

	@Test
	void serverErrorsBecomeUnavailable() {
		server.reply("/ai/recommend", new Reply(500, "{\"detail\":\"boom\"}", 0));
		assertThatThrownBy(() -> client("").recommend("x", null)).isInstanceOf(AiServiceUnavailableException.class);

		server.reply("/ai/recommend", new Reply(401, "{\"detail\":\"invalid internal token\"}", 0));
		assertThatThrownBy(() -> client("wrong").recommend("x", null))
				.isInstanceOf(AiServiceUnavailableException.class);

		server.reply("/ai/recommend", new Reply(422, "{\"detail\":[]}", 0));
		assertThatThrownBy(() -> client("").recommend("x", null)).isInstanceOf(AiServiceUnavailableException.class);
	}

	@Test
	void connectionRefusedBecomesUnavailable() throws IOException {
		var down = new HttpAiServiceClient(FakeAiServer.closedPortUrl(), "", 500, 1000);
		assertThatThrownBy(() -> down.ask("anything at all")).isInstanceOf(AiServiceUnavailableException.class);
	}

	@Test
	void slowResponsesTimeOutQuicklyInsteadOfHanging() {
		server.reply("/ai/rag/ask", new Reply(200, FakeAiServer.ASK_OK, 2500));
		var fast = new HttpAiServiceClient(server.url(), "", 500, 300);

		long started = System.nanoTime();
		assertThatThrownBy(() -> fast.ask("When to buy insurance?")).isInstanceOf(AiServiceUnavailableException.class);
		assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(2000);
	}

	@Test
	void invalidOrIncompleteBodiesAreRejected() {
		server.reply("/ai/recommend", Reply.ok("not json"));
		assertThatThrownBy(() -> client("").recommend("x", null)).isInstanceOf(AiServiceUnavailableException.class);

		server.reply("/ai/recommend", Reply.ok("{\"recommendations\":null}"));
		assertThatThrownBy(() -> client("").recommend("x", null)).isInstanceOf(AiServiceUnavailableException.class);

		String four = "{\"recommendations\":[" + String.join(",", java.util.Collections.nCopies(4,
				"{\"rank\":1,\"destination_id\":\"a\",\"name\":\"A\",\"score\":10,\"factors\":[]}")) + "]}";
		server.reply("/ai/recommend", Reply.ok(four));
		assertThatThrownBy(() -> client("").recommend("x", null)).isInstanceOf(AiServiceUnavailableException.class);

		server.reply("/ai/recommend", Reply.ok("{\"recommendations\":[{\"destination_id\":\"a\",\"name\":\"A\","
				+ "\"score\":250,\"factors\":[]}]}"));
		assertThatThrownBy(() -> client("").recommend("x", null)).isInstanceOf(AiServiceUnavailableException.class);

		server.reply("/ai/rag/ask", Reply.ok("{\"answer\":\"x\",\"grounded\":true,\"refused\":false,\"sources\":[]}"));
		assertThatThrownBy(() -> client("").ask("anything at all")).isInstanceOf(AiServiceUnavailableException.class);

		server.reply("/ai/explain-readiness", Reply.ok("{\"explanation\":\"  \"}"));
		var snapshot = new ReadinessSnapshot(40, "OFF_TRACK", true, 10L, null, "USD", List.of(), List.of(), List.of());
		assertThatThrownBy(() -> client("").explainReadiness(snapshot))
				.isInstanceOf(AiServiceUnavailableException.class);
	}

	@Test
	void snapshotIsSentAsSnakeCaseJson() {
		server.reply("/ai/explain-readiness", Reply.ok(FakeAiServer.EXPLAIN_OK));
		var snapshot = new ReadinessSnapshot(41.5, "OFF_TRACK", true, 24L, new java.math.BigDecimal("200.00"), "EUR",
				List.of(), List.of(new AiDtos.SnapshotTask("Renew passport", "PENDING", "overdue")), List.of());

		var result = client("").explainReadiness(snapshot);

		assertThat(result.explanation()).startsWith("Coach");
		assertThat(result.keyRisks()).containsExactly("Renew passport");
		String sent = server.received("/ai/explain-readiness").body();
		assertThat(sent).contains("\"at_risk\":true", "\"days_to_departure\":24", "\"critical_tasks\"",
				"\"currency_code\":\"EUR\"", "\"budget_shortfall\":200.00");
	}
}
