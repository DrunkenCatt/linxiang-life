package com.hmdp.utils;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;

@Component
public class RateLimiter {
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>(
            "local now = redis.call('time')[1] * 1000 + math.floor(redis.call('time')[2] / 1000) " +
            "local min = now - tonumber(ARGV[2]) " +
            "redis.call('zremrangebyscore', KEYS[1], 0, min) " +
            "local count = redis.call('zcard', KEYS[1]) " +
            "if count >= tonumber(ARGV[1]) then return 0 end " +
            "redis.call('zadd', KEYS[1], now, ARGV[3]) " +
            "redis.call('expire', KEYS[1], math.ceil(tonumber(ARGV[2]) / 1000) + 1) " +
            "return 1", Long.class);

    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public boolean allow(String key, int limit, long windowMillis) {
        String member = Long.toString(System.nanoTime());
        return Long.valueOf(1).equals(redis.execute(SCRIPT, Collections.singletonList(key),
                Integer.toString(limit), Long.toString(windowMillis), member));
    }
}
