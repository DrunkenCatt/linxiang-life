package com.hmdp;

import com.hmdp.entity.Shop;
import com.hmdp.utils.RedisUtils;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ShopCacheTest {
    @SuppressWarnings("unchecked")
    @Test
    void cachesAColdMissAndDoesNotQueryDatabaseOnTheNegativeHit() throws Exception {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        RedissonClient redisson = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        Function<Long, Shop> loader = mock(Function.class);
        when(redis.opsForValue()).thenReturn(values);
        when(redisson.getLock("lock:shop:7")).thenReturn(lock);
        when(lock.tryLock(2, TimeUnit.SECONDS)).thenReturn(true);
        when(values.get("cache:shop:7")).thenReturn(null, null, "");

        RedisUtils cache = new RedisUtils(redis, redisson);
        try {
            assertNull(cache.queryShop(7L, loader));
            assertNull(cache.queryShop(7L, loader));
            verify(loader, times(1)).apply(7L);
            verify(values).set("cache:shop:7", "", 2L, TimeUnit.MINUTES);
        } finally {
            cache.shutdown();
        }
    }
}
