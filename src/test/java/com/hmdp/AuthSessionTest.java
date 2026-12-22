package com.hmdp;

import com.hmdp.service.impl.UserServiceImpl;
import com.hmdp.utils.RefreshTokenInterceptor;
import com.hmdp.utils.RateLimiter;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthSessionTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @AfterEach
    void clearUser() {
        UserHolder.removeUser();
    }

    @Test
    void setsExpiryOnThePhoneSpecificCode() {
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        UserServiceImpl service = new UserServiceImpl();
        ReflectionTestUtils.setField(service, "stringRedisTemplate", redis);
        RateLimiter limiter = mock(RateLimiter.class);
        when(limiter.allow(anyString(), anyInt(), anyLong())).thenReturn(true);
        ReflectionTestUtils.setField(service, "rateLimiter", limiter);

        service.sendCode("13800000000", null);

        verify(values).set(eq("login:code:13800000000"), matches("[0-9]{6}"), eq(2L), eq(TimeUnit.MINUTES));
    }

    @Test
    void refreshesTheSpecificSessionInMinutes() throws Exception {
        @SuppressWarnings("unchecked")
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class);
        when(redis.opsForHash()).thenReturn(hashes);
        when(hashes.entries("login:token:demo")).thenReturn(Collections.singletonMap("id", "1"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("authorization", "demo");

        new RefreshTokenInterceptor(redis).preHandle(request, new MockHttpServletResponse(), new Object());

        verify(redis).expire("login:token:demo", 30L, TimeUnit.MINUTES);
    }
}
