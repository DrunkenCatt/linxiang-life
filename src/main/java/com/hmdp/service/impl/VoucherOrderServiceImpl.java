package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.utils.RedisIdWorker;
import com.hmdp.utils.RateLimiter;
import org.springframework.scheduling.annotation.Scheduled;
import java.time.LocalDateTime;
import java.util.List;
import com.hmdp.utils.UserHolder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;

import static com.hmdp.utils.RedisConstants.SECKILL_STOCK_KEY;

@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder>
        implements IVoucherOrderService {
    private static final DefaultRedisScript<Long> RESERVE_ORDER = new DefaultRedisScript<>();

    static {
        RESERVE_ORDER.setLocation(new ClassPathResource("seckill.lua"));
        RESERVE_ORDER.setResultType(Long.class);
    }

    private final StringRedisTemplate redis;
    private final RedisIdWorker idWorker;
    private final ISeckillVoucherService stock;
    private final RateLimiter rateLimiter;

    public VoucherOrderServiceImpl(StringRedisTemplate redis, RedisIdWorker idWorker,
                                   ISeckillVoucherService stock, RateLimiter rateLimiter) {
        this.redis = redis;
        this.idWorker = idWorker;
        this.stock = stock;
        this.rateLimiter = rateLimiter;
    }

    @Override
    public Result seckillVoucher(Long voucherId) {
        if (voucherId == null || voucherId <= 0) {
            return Result.fail("优惠券不存在");
        }
        String userId = UserHolder.getUser().getId().toString();
        if (!rateLimiter.allow("rate:seckill:" + userId, 20, 1000L)) {
            return Result.fail("请求过于频繁");
        }
        long orderId = idWorker.nextId("order");
        Long reserved = redis.execute(RESERVE_ORDER,
                Arrays.asList(SECKILL_STOCK_KEY + voucherId, "seckill:order:" + voucherId,
                        "stream.orders", "seckill:window:" + voucherId),
                voucherId.toString(), userId, Long.toString(orderId));
        if (Long.valueOf(1).equals(reserved)) {
            return Result.fail("库存不足");
        }
        if (Long.valueOf(2).equals(reserved)) {
            return Result.fail("用户不能重复购买");
        }
        if (!Long.valueOf(0).equals(reserved)) {
            return Result.fail("优惠券不在秒杀时段");
        }
        return Result.ok(orderId);
    }

    @Override
    @Transactional
    public void persistOrder(VoucherOrder order) {
        if (query().eq("voucher_id", order.getVoucherId()).eq("user_id", order.getUserId()).count() > 0) {
            return;
        }
        boolean decremented = stock.update().setSql("stock = stock - 1")
                .eq("voucher_id", order.getVoucherId()).gt("stock", 0).update();
        if (!decremented) {
            throw new IllegalStateException("Database stock unavailable for order " + order.getId());
        }
        if (!save(order)) {
            throw new IllegalStateException("Could not persist order " + order.getId());
        }
    }

    @Override
    @Transactional
    public boolean payOrder(Long orderId, Long userId) {
        return update().set("status", 2).set("pay_time", LocalDateTime.now())
                .eq("id", orderId).eq("user_id", userId).eq("status", 1).update();
    }

    @Override
    @Transactional
    public boolean cancelOrder(Long orderId, Long userId) {
        VoucherOrder order = query().eq("id", orderId).eq("user_id", userId)
                .eq("status", 1).list().stream().findFirst().orElse(null);
        if (order == null) return false;
        if (!update().set("status", 4).set("update_time", LocalDateTime.now())
                .eq("id", orderId).eq("status", 1).update()) return false;
        stock.update().setSql("stock = stock + 1").eq("voucher_id", order.getVoucherId()).update();
        redis.opsForValue().increment(SECKILL_STOCK_KEY + order.getVoucherId());
        redis.opsForSet().remove("seckill:order:" + order.getVoucherId(), userId.toString());
        return true;
    }

    @Scheduled(fixedDelayString = "${app.orders.expire-delay-ms:60000}")
    @Transactional
    public void cancelExpiredOrders() {
        List<VoucherOrder> expired = query().eq("status", 1)
                .lt("create_time", LocalDateTime.now().minusMinutes(15)).list();
        for (VoucherOrder order : expired) {
            cancelOrder(order.getId(), order.getUserId());
        }
    }
}
