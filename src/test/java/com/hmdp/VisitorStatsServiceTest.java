package com.hmdp;

import com.hmdp.service.VisitorStatsService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HyperLogLogOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class VisitorStatsServiceTest {
    @Test
    void recordsVisitorAndReturnsHyperLogLogCount() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        HyperLogLogOperations<String, String> hll = mock(HyperLogLogOperations.class);
        when(redis.opsForHyperLogLog()).thenReturn(hll);
        when(hll.size("stats:uv")).thenReturn(7L);
        VisitorStatsService service = new VisitorStatsService(redis);

        assertEquals(7L, service.record("visitor-1"));
        verify(hll).add("stats:uv", "visitor-1");
    }
}