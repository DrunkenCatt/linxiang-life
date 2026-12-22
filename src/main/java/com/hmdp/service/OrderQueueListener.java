package com.hmdp.service;

import com.hmdp.entity.VoucherOrder;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import static com.hmdp.config.OrderMessaging.ORDER_QUEUE;

@Component
public class OrderQueueListener {
    private final IVoucherOrderService orders;

    public OrderQueueListener(IVoucherOrderService orders) {
        this.orders = orders;
    }

    @RabbitListener(queues = ORDER_QUEUE)
    public void createOrder(VoucherOrder order) {
        orders.persistOrder(order);
    }
}
