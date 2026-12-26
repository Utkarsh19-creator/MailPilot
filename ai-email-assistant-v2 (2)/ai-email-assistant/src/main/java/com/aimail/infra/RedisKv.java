package com.aimail.infra;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/** Redis-backed store (docker profile). Shared by every app instance. */
@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true")
public class RedisKv implements KeyValueStore {
    private final StringRedisTemplate redis;

    public RedisKv(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<String> get(String key) {
        return Optional.ofNullable(redis.opsForValue().get(key));
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        redis.opsForValue().set(key, value, ttl);
    }

    @Override
    public boolean setIfAbsent(String key, String value, Duration ttl) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, value, ttl));
    }

    @Override
    public long increment(String key, Duration ttlIfNew) {
        Long n = redis.opsForValue().increment(key);
        if (n != null && n == 1L) redis.expire(key, ttlIfNew);
        return n == null ? 0 : n;
    }

    @Override
    public void delete(String key) {
        redis.delete(key);
    }
}
