package com.hmdp.utils;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.hmdp.entity.Shop;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.hmdp.utils.RedisConstants.*;

@Slf4j
@Component
public class RedisUtils {
    private final StringRedisTemplate redis;
    private final RedissonClient redisson;
    private final Set<Long> refreshing = ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor rebuilds = new ThreadPoolExecutor(
            2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64));

    public RedisUtils(StringRedisTemplate redis, RedissonClient redisson) {
        this.redis = redis;
        this.redisson = redisson;
    }

    public Shop queryShop(Long id, Function<Long, Shop> loadShop) {
        String key = CACHE_SHOP_KEY + id;
        String cached = redis.opsForValue().get(key);
        if ("".equals(cached)) {
            return null;
        }
        RedisData entry = parse(cached);
        if (entry == null) {
            return loadUnderLock(id, cached, loadShop);
        }
        if (entry.getExpireTime().isBefore(LocalDateTime.now())) {
            refresh(id, cached, loadShop);
        }
        return JSONUtil.toBean((JSONObject) entry.getData(), Shop.class);
    }

    public void invalidateShop(Long id) {
        RLock lock = redisson.getLock(LOCK_SHOP_KEY + id);
        lock.lock();
        try {
            redis.delete(CACHE_SHOP_KEY + id);
        } finally {
            lock.unlock();
        }
    }

    private Shop loadUnderLock(Long id, String previous, Function<Long, Shop> loadShop) {
        RLock lock = redisson.getLock(LOCK_SHOP_KEY + id);
        try {
            if (!lock.tryLock(2, TimeUnit.SECONDS)) {
                return loadShop.apply(id);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted rebuilding shop cache", e);
        }
        try {
            String key = CACHE_SHOP_KEY + id;
            String newer = redis.opsForValue().get(key);
            if (!Objects.equals(newer, previous)) {
                if ("".equals(newer)) {
                    return null;
                }
                RedisData entry = parse(newer);
                if (entry != null) {
                    return JSONUtil.toBean((JSONObject) entry.getData(), Shop.class);
                }
            }
            Shop shop = loadShop.apply(id);
            if (shop == null) {
                redis.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
            } else {
                RedisData cached = RedisData.builder()
                        .data(shop)
                        .expireTime(LocalDateTime.now().plusMinutes(5))
                        .build();
                redis.opsForValue().set(key, JSONUtil.toJsonStr(cached), CACHE_SHOP_TTL, TimeUnit.MINUTES);
            }
            return shop;
        } finally {
            lock.unlock();
        }
    }

    private RedisData parse(String cached) {
        if (cached == null) {
            return null;
        }
        RedisData entry = JSONUtil.toBean(cached, RedisData.class);
        return entry.getExpireTime() != null && entry.getData() instanceof JSONObject ? entry : null;
    }

    private void refresh(Long id, String cached, Function<Long, Shop> loadShop) {
        if (!refreshing.add(id)) {
            return;
        }
        try {
            rebuilds.execute(() -> {
                try {
                    loadUnderLock(id, cached, loadShop);
                } catch (RuntimeException e) {
                    log.warn("Shop {} cache rebuild failed", id, e);
                } finally {
                    refreshing.remove(id);
                }
            });
        } catch (RejectedExecutionException e) {
            refreshing.remove(id);
        }
    }

    @PreDestroy
    public void shutdown() {
        rebuilds.shutdownNow();
    }
}
