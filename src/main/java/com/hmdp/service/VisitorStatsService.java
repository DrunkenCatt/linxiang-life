package com.hmdp.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import static com.hmdp.utils.RedisConstants.UV_KEY;

@Service
public class VisitorStatsService {
    private final StringRedisTemplate redis;

    public VisitorStatsService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public long record(String visitorId) {
        if (visitorId == null || visitorId.trim().isEmpty() || visitorId.length() > 128) {
            throw new IllegalArgumentException("visitorId is invalid");
        }
        redis.opsForHyperLogLog().add(UV_KEY, visitorId);
        return count();
    }

    public long count() {
        Long count = redis.opsForHyperLogLog().size(UV_KEY);
        return count == null ? 0L : count;
    }
}