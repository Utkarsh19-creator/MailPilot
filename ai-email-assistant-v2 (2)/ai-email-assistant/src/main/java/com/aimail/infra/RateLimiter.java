package com.aimail.infra;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Fixed-window rate limiter on top of {@link KeyValueStore}. Fails open if the store is down. */
@Component
public class RateLimiter {
    private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);
    private final KeyValueStore kv;

    public RateLimiter(KeyValueStore kv) {
        this.kv = kv;
    }

    public boolean allow(String bucket, long accountId, int limit, Duration window) {
        try {
            long slot = System.currentTimeMillis() / window.toMillis();
            long n = kv.increment("rl:" + bucket + ":" + accountId + ":" + slot, window);
            return n <= limit;
        } catch (RuntimeException e) {
            log.warn("rate limiter unavailable, allowing request: {}", e.toString());
            return true;
        }
    }
}
