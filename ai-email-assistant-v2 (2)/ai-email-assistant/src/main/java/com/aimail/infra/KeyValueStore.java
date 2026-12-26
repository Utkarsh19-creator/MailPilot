package com.aimail.infra;

import java.time.Duration;
import java.util.Optional;

/**
 * Tiny key-value abstraction used for the AI result cache, rate limits, the sync lock and the saved
 * evaluation report. Backed by Redis in the docker profile and by an in-memory map when running locally,
 * so the app works either way.
 */
public interface KeyValueStore {
    Optional<String> get(String key);

    void put(String key, String value, Duration ttl);

    /** Atomically sets the key only if it does not exist (or expired). Returns true if this call set it. */
    boolean setIfAbsent(String key, String value, Duration ttl);

    /** Atomically increments a counter; the TTL is applied when the counter is created. */
    long increment(String key, Duration ttlIfNew);

    void delete(String key);
}
