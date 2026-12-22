package com.hmdp;

import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Voucher;
import com.hmdp.entity.VoucherOrder;
import com.hmdp.service.ConfirmedPublisher;
import com.hmdp.service.ISeckillVoucherService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.IVoucherService;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static com.hmdp.config.OrderMessaging.ORDER_QUEUE;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "logging.level.com.hmdp=info")
@EnabledIfEnvironmentVariable(named = "LINXIANG_INTEGRATION", matches = "true")
class OrderPipelineIntegrationTest {
    @Autowired private IVoucherService vouchers;
    @Autowired private IVoucherOrderService orders;
    @Autowired private ISeckillVoucherService stock;
    @Autowired private ConfirmedPublisher publisher;

    @Test
    void reservesAndPersistsThroughRabbitMqWithoutDoubleDecrement() throws Exception {
        Voucher voucher = activeVoucher(2);
        long orderId = reserve(voucher.getId(), 110L);

        VoucherOrder persisted = awaitOrder(orderId);
        assertEquals(voucher.getId(), persisted.getVoucherId());
        assertEquals(110L, persisted.getUserId());
        assertEquals(1, stock.getById(voucher.getId()).getStock());

        publisher.send(ORDER_QUEUE, persisted);
        long nextId = reserve(voucher.getId(), 111L);
        awaitOrder(nextId);
        assertEquals(0, stock.getById(voucher.getId()).getStock());
        assertEquals(2, orders.query().eq("voucher_id", voucher.getId()).count());
    }

    private Voucher activeVoucher(int quantity) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Voucher voucher = new Voucher().setShopId(1L).setTitle("Integration voucher")
                .setPayValue(100L).setActualValue(200L).setType(1)
                .setStock(quantity).setBeginTime(now.minusMinutes(1)).setEndTime(now.plusHours(1));
        vouchers.addSeckillVoucher(voucher);
        return voucher;
    }

    private long reserve(Long voucherId, long userId) {
        UserDTO user = new UserDTO();
        user.setId(userId);
        UserHolder.saveUser(user);
        try {
            Result result = orders.seckillVoucher(voucherId);
            assertTrue(result.getSuccess(), result.getErrorMsg());
            assertFalse(orders.seckillVoucher(voucherId).getSuccess());
            return (Long) result.getData();
        } finally {
            UserHolder.removeUser();
        }
    }

    private VoucherOrder awaitOrder(long orderId) throws InterruptedException {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(12);
        while (System.nanoTime() < deadline) {
            VoucherOrder order = orders.getById(orderId);
            if (order != null) {
                return order;
            }
            Thread.sleep(100);
        }
        return fail("RabbitMQ order was not persisted: " + orderId);
    }
}
