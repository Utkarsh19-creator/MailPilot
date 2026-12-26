package com.aimail.infra;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Default store when Redis is off. Single-process only. */
@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryKv implements KeyValueStore {
    private record Entry(String value, long expiresAt) {
        boolean expired(long now) {
            return expiresAt < now;
        }
    }

    private static final int MAX_ENTRIES = 5000;
    private final ConcurrentHashMap<String, Entry> map = new ConcurrentHashMap<>();

    @Override
    public Optional<String> get(String key) {
        Entry e = map.get(key);
        if (e == null) return Optional.empty();
        if (e.expired(System.currentTimeMillis())) {
            map.remove(key, e);
            return Optional.empty();
        }
        return Optional.of(e.value());
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        purgeIfLarge();
        map.put(key, new Entry(value, System.currentTimeMillis() + ttl.toMillis()));
    }

    @Override
    public boolean setIfAbsent(String key, String value, Duration ttl) {
        long now = System.currentTimeMillis();
        boolean[] won = {false};
        map.compute(key, (k, old) -> {
            if (old == null || old.expired(now)) {
                won[0] = true;
                return new Entry(value, now + ttl.toMillis());
            }
            return old;
        });
        return won[0];
    }

    @Override
    public long increment(String key, Duration ttlIfNew) {
        long now = System.currentTimeMillis();
        long[] result = {0};
        map.compute(key, (k, old) -> {
            if (old == null || old.expired(now)) {
                result[0] = 1;
                return new Entry("1", now + ttlIfNew.toMillis());
            }
            long n = Long.parseLong(old.value()) + 1;
            result[0] = n;
            return new Entry(Long.toString(n), old.expiresAt());
        });
        return result[0];
    }

    @Override
    public void delete(String key) {
        map.remove(key);
    }

    private void purgeIfLarge() {
        if (map.size() < MAX_ENTRIES) return;
        long now = System.currentTimeMillis();
        map.entrySet().removeIf(e -> e.getValue().expired(now));
    }
}
