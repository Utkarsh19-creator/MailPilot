package com.aimail.infra;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class InMemoryKvTest {
    @Test
    void putGetAndExpiry() throws Exception {
        InMemoryKv kv = new InMemoryKv();
        kv.put("a", "1", Duration.ofMillis(30));
        assertEquals("1", kv.get("a").orElseThrow());
        Thread.sleep(60);
        assertTrue(kv.get("a").isEmpty());
    }

    @Test
    void setIfAbsentWorksAsALock() {
        InMemoryKv kv = new InMemoryKv();
        assertTrue(kv.setIfAbsent("lock", "x", Duration.ofSeconds(5)));
        assertFalse(kv.setIfAbsent("lock", "y", Duration.ofSeconds(5)));
        kv.delete("lock");
        assertTrue(kv.setIfAbsent("lock", "z", Duration.ofSeconds(5)));
    }

    @Test
    void incrementCountsWithinWindow() {
        InMemoryKv kv = new InMemoryKv();
        assertEquals(1, kv.increment("c", Duration.ofSeconds(5)));
        assertEquals(2, kv.increment("c", Duration.ofSeconds(5)));
        assertEquals(3, kv.increment("c", Duration.ofSeconds(5)));
    }
}
