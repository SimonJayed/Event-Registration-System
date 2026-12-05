package com.cubetech.eventregistration.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryRateLimiter {

	private static final int PRUNE_THRESHOLD = 10_000;

	private final ConcurrentHashMap<BucketKey, WindowState> buckets = new ConcurrentHashMap<>();
	private final Clock clock;

	public InMemoryRateLimiter() {
		this(Clock.systemUTC());
	}

	public InMemoryRateLimiter(Clock clock) {
		this.clock = clock;
	}

	public boolean tryAcquire(String bucketName, String clientIp, int maxRequests, Duration window) {
		if (maxRequests <= 0) {
			return false;
		}
		Instant now = clock.instant();
		if (buckets.size() > PRUNE_THRESHOLD) {
			pruneExpired(now, window);
		}

		BucketKey key = new BucketKey(bucketName, clientIp);
		boolean[] allowed = new boolean[1];
		buckets.compute(key, (ignored, existing) -> {
			if (existing == null || !now.isBefore(existing.windowStart().plus(window))) {
				allowed[0] = true;
				return new WindowState(now, 1);
			}
			if (existing.count() < maxRequests) {
				allowed[0] = true;
				return new WindowState(existing.windowStart(), existing.count() + 1);
			}
			allowed[0] = false;
			return existing;
		});
		return allowed[0];
	}

	private void pruneExpired(Instant now, Duration window) {
		buckets.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().windowStart().plus(window)));
	}

	private record BucketKey(String bucketName, String clientIp) {
	}

	private record WindowState(Instant windowStart, int count) {
	}
}
