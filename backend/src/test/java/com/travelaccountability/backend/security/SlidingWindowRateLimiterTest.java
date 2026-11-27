package com.travelaccountability.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class SlidingWindowRateLimiterTest {

	private final AtomicLong now = new AtomicLong(1_000_000);

	private SlidingWindowRateLimiter limiter(int limit) {
		return new SlidingWindowRateLimiter(limit, 60_000, now::get);
	}

	@Test
	void allowsUpToTheLimitThenRejectsWithRetryAfter() {
		SlidingWindowRateLimiter l = limiter(3);
		for (int i = 0; i < 3; i++) {
			assertThat(l.tryAcquire("1.1.1.1").allowed()).isTrue();
			now.addAndGet(1_000);
		}
		SlidingWindowRateLimiter.Decision d = l.tryAcquire("1.1.1.1");
		assertThat(d.allowed()).isFalse();
		assertThat(d.retryAfterMillis()).isEqualTo(60_000 - 3_000); // oldest hit leaves the window
	}

	@Test
	void windowSlidesInsteadOfResettingAtFixedBoundaries() {
		SlidingWindowRateLimiter l = limiter(2);
		assertThat(l.tryAcquire("k").allowed()).isTrue(); // t = 0
		now.addAndGet(30_000);
		assertThat(l.tryAcquire("k").allowed()).isTrue(); // t = 30s
		now.addAndGet(29_999);
		assertThat(l.tryAcquire("k").allowed()).isFalse(); // t = 59.999s: both still inside
		now.addAndGet(1);
		assertThat(l.tryAcquire("k").allowed()).isTrue(); // t = 60s: the first hit expired
		assertThat(l.tryAcquire("k").allowed()).isFalse();
	}

	@Test
	void keysAreIndependent() {
		SlidingWindowRateLimiter l = limiter(1);
		assertThat(l.tryAcquire("a").allowed()).isTrue();
		assertThat(l.tryAcquire("a").allowed()).isFalse();
		assertThat(l.tryAcquire("b").allowed()).isTrue();
	}

	@Test
	void rejectsInvalidConfiguration() {
		assertThatThrownBy(() -> new SlidingWindowRateLimiter(0, 1000, now::get)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new SlidingWindowRateLimiter(1, 0, now::get)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void neverAdmitsMoreThanTheLimitUnderConcurrency() throws Exception {
		SlidingWindowRateLimiter l = limiter(20);
		int threads = 16;
		int perThread = 50;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch go = new CountDownLatch(1);
		ConcurrentLinkedQueue<Boolean> results = new ConcurrentLinkedQueue<>();
		for (int t = 0; t < threads; t++) {
			pool.submit(() -> {
				go.await();
				for (int i = 0; i < perThread; i++) {
					results.add(l.tryAcquire("same-ip").allowed());
				}
				return null;
			});
		}
		go.countDown();
		pool.shutdown();
		assertThat(pool.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
		assertThat(results).hasSize(threads * perThread);
		assertThat(results.stream().filter(Boolean::booleanValue).count()).isEqualTo(20);
	}
}
