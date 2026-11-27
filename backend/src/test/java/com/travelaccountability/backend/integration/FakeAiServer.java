package com.travelaccountability.backend.integration;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Minimal stand-in for the FastAPI service, backed by the JDK HTTP server (no extra dependency). */
final class FakeAiServer implements AutoCloseable {

	record Reply(int status, String body, long delayMs) {
		static Reply ok(String body) {
			return new Reply(200, body, 0);
		}
	}

	record Received(String body, String internalToken) {
	}

	static final String RECOMMEND_OK = """
			{"context":{"duration_days":3,"travelers":2,"party":"couple","budget_tier":"MINIMUM","interests":["relaxation"],
			 "energy_level":"low","crowd_preference":"low","season":null,"scope":null,"extraction_method":"rules"},
			 "shortlist_size":8,"generated_by":"weighted-scoring+local-tfidf+numpy","unexpected_new_field":true,
			 "recommendations":[
			  {"rank":1,"destination_id":"rishikesh","name":"Rishikesh","country":"India","region":"Uttarakhand","state":"Uttarakhand","latitude":30.10833,"longitude":78.29722,
			   "image_url":"https://example.test/rishikesh.jpg","nearest_hub":"Jolly Grant airport","budget_tier":"MINIMUM","ideal_duration_days":[2,4],"score":71.5,
			   "semantic_similarity":0.31,"explanation":"Ranks #1","highlights":["yoga"],"visa_and_prep_notes":"Domestic trip.",
			   "factors":[{"name":"budget_compatibility","score":1.0,"weight":0.4,"contribution":40.0,"applied":true,"detail":"matches"}]},
			  {"rank":2,"destination_id":"hampi","name":"Hampi","country":"India","region":"Karnataka","score":60.0,
			   "semantic_similarity":null,"explanation":"Ranks #2","highlights":[],"visa_and_prep_notes":"",
			   "factors":[]}]}
			""";

	static final String ASK_OK = """
			{"answer":"Based on the travel knowledge base:\\n- Start passport renewal early.","grounded":true,"refused":false,
			 "top_similarity":0.42,"term_coverage":1.0,"generated_by":"extractive-local",
			 "sources":[{"id":"kb:01-visa#passport-first","title":"Visa - Passport first","source":"01-visa.md","kind":"knowledge",
			             "score":0.42,"excerpt":"A passport is the first dependency"}]}
			""";

	static final String ASK_REFUSED = """
			{"answer":"I can't answer that from the travel knowledge base.","grounded":false,"refused":true,
			 "top_similarity":0.05,"term_coverage":0.0,"generated_by":"refusal-policy","sources":[]}
			""";

	static final String EXPLAIN_OK = """
			{"explanation":"Coach: focus on the passport first.","key_risks":["Renew passport"],
			 "next_steps":["Expedite passport renewal"],"generated_by":"fake-llm"}
			""";

	private final HttpServer server;
	private final Map<String, Reply> replies = new ConcurrentHashMap<>();
	private final Map<String, Received> received = new ConcurrentHashMap<>();

	FakeAiServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			String path = exchange.getRequestURI().getPath();
			String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			received.put(path, new Received(body, exchange.getRequestHeaders().getFirst("X-Internal-Token")));
			Reply reply = replies.getOrDefault(path, new Reply(404, "{}", 0));
			try {
				Thread.sleep(reply.delayMs());
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			try {
				exchange.sendResponseHeaders(reply.status(), bytes.length);
				exchange.getResponseBody().write(bytes);
			}
			catch (IOException ignored) {
				// client gave up (timeout test)
			}
			finally {
				exchange.close();
			}
		});
		server.start();
	}

	String url() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	FakeAiServer reply(String path, Reply reply) {
		replies.put(path, reply);
		return this;
	}

	Received received(String path) {
		return received.get(path);
	}

	void reset() {
		replies.clear();
		received.clear();
	}

	/** A localhost port with nothing listening: connections are refused. */
	static String closedPortUrl() throws IOException {
		try (ServerSocket socket = new ServerSocket(0)) {
			return "http://127.0.0.1:" + socket.getLocalPort();
		}
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
