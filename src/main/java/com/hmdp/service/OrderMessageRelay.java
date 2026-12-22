package com.hmdp.service;

import com.hmdp.entity.VoucherOrder;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static com.hmdp.config.OrderMessaging.ORDER_QUEUE;

@Component
public class OrderMessageRelay {
    private static final String STREAM = "stream.orders";
    private static final String GROUP = "g1";
    private static final String CONSUMER = "c1";
    private boolean initialized;
    private final StringRedisTemplate redis;
    private final ConfirmedPublisher publisher;

    public OrderMessageRelay(StringRedisTemplate redis, ConfirmedPublisher publisher) {
        this.redis = redis;
        this.publisher = publisher;
    }

    @Scheduled(fixedDelayString = "${app.orders.relay-delay-ms:300}")
    public void forwardReservations() {
        if (!initialized) {
            createGroup();
            initialized = true;
        }
        try {
            relay(ReadOffset.from("0"));
            relay(ReadOffset.lastConsumed());
        } catch (RedisSystemException e) {
            initialized = false;
            throw e;
        }
    }

    private void relay(ReadOffset offset) {
        List<MapRecord<String, Object, Object>> records = redis.opsForStream().read(
                Consumer.from(GROUP, CONSUMER), StreamReadOptions.empty().count(16),
                StreamOffset.create(STREAM, offset));
        if (records == null) {
            return;
        }
        for (MapRecord<String, Object, Object> record : records) {
            Map<Object, Object> values = record.getValue();
            VoucherOrder order = new VoucherOrder()
                    .setId(Long.valueOf(values.get("id").toString()))
                    .setUserId(Long.valueOf(values.get("userId").toString()))
                    .setVoucherId(Long.valueOf(values.get("voucherId").toString()));
            publisher.send(ORDER_QUEUE, order);
            redis.opsForStream().acknowledge(STREAM, GROUP, record.getId());
        }
    }

    private void createGroup() {
        try {
            redis.execute((RedisCallback<String>) connection -> connection.streamCommands()
                    .xGroupCreate(STREAM.getBytes(StandardCharsets.UTF_8), GROUP, ReadOffset.from("0"), true));
        } catch (RedisSystemException e) {
            if (e.getMostSpecificCause().getMessage() == null ||
                    !e.getMostSpecificCause().getMessage().contains("BUSYGROUP")) {
                throw e;
            }
        }
    }
}
