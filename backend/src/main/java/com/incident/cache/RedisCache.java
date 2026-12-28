package com.incident.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Redis 缓存旁路层：Redis 不可用时自动降级为 no-op（缓存旁路，不影响主链路）；
 * 统计 hits/misses/puts 进 /api/cache/stats
 */
@Slf4j
@Component
public class RedisCache {

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();
    private final AtomicLong puts = new AtomicLong();
    private final AtomicLong errors = new AtomicLong();
    private volatile Boolean available;

    public RedisCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public boolean available() {
        Boolean a = available;
        if (a != null) return a;
        try {
            redis.execute((org.springframework.data.redis.core.RedisCallback<Object>) conn -> {
                conn.ping();
                return null;
            });
            available = true;
        } catch (Exception e) {
            available = false;
            log.warn("[redis-cache] 不可用，缓存旁路: {}", e.getMessage());
        }
        return available;
    }

    public <T> T get(String key, Class<T> type) {
        if (!available()) return null;
        try {
            String v = redis.opsForValue().get(key);
            if (v == null) {
                misses.incrementAndGet();
                return null;
            }
            hits.incrementAndGet();
            return mapper.readValue(v, type);
        } catch (Exception e) {
            errors.incrementAndGet();
            log.warn("[redis-cache] get 失败 {}: {}", key, e.getMessage());
            return null;
        }
    }

    public String getString(String key) {
        if (!available()) return null;
        try {
            String v = redis.opsForValue().get(key);
            if (v == null) misses.incrementAndGet(); else hits.incrementAndGet();
            return v;
        } catch (Exception e) {
            errors.incrementAndGet();
            return null;
        }
    }

    public void put(String key, Object value, Duration ttl) {
        if (!available()) return;
        try {
            String json = value instanceof String s ? s : mapper.writeValueAsString(value);
            redis.opsForValue().set(key, json, ttl);
            puts.incrementAndGet();
        } catch (Exception e) {
            errors.incrementAndGet();
            log.warn("[redis-cache] put 失败 {}: {}", key, e.getMessage());
        }
    }

    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("available", available());
        m.put("hits", hits.get());
        m.put("misses", misses.get());
        m.put("puts", puts.get());
        m.put("errors", errors.get());
        return m;
    }
}
