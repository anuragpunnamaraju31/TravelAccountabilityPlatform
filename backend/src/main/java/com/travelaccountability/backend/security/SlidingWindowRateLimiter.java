package com.travelaccountability.backend.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * In-memory sliding-window-log rate limiter: at most {@code limit} accepted calls per key in any window of
 * {@code windowMillis}. Thread-safe (one lock per key). State lives in this JVM only, so with several
 * backend instances each enforces its own limit; that is acceptable for this single-instance deployment.
 */
public final class SlidingWindowRateLimiter {

	/** Outcome of one attempt; {@code retryAfterMillis} is 0 when allowed. */
	public record Decision(boolean allowed, long retryAfterMillis) {
	}

	private static final int SWEEP_EVERY = 256;
	private static final int MAX_KEYS = 50_000;

	private final int limit;
	private final long windowMillis;
	private final LongSupplier nowMillis;
	private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
	private int callsSinceSweep;

	public SlidingWindowRateLimiter(int limit, long windowMillis, LongSupplier nowMillis) {
		if (limit < 1 || windowMillis < 1) {
			throw new IllegalArgumentException("limit and window must be positive");
		}
		this.limit = limit;
		this.windowMillis = windowMillis;
		this.nowMillis = nowMillis;
	}

	public Decision tryAcquire(String key) {
		long now = nowMillis.getAsLong();
		sweepOccasionally(now);
		Deque<Long> log = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
		synchronized (log) {
			while (!log.isEmpty() && log.peekFirst() <= now - windowMillis) {
				log.pollFirst();
			}
			if (log.size() >= limit) {
				return new Decision(false, Math.max(1, log.peekFirst() + windowMillis - now));
			}
			log.addLast(now);
			return new Decision(true, 0);
		}
	}

	/** Drops idle keys so the map cannot grow without bound. */
	private synchronized void sweepOccasionally(long now) {
		if (++callsSinceSweep < SWEEP_EVERY && hits.size() < MAX_KEYS) {
			return;
		}
		callsSinceSweep = 0;
		hits.entrySet().removeIf(e -> {
			Deque<Long> log = e.getValue();
			synchronized (log) {
				return log.isEmpty() || log.peekLast() <= now - windowMillis;
			}
		});
	}
}
