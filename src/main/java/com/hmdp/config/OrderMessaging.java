package com.hmdp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class OrderMessaging {
    public static final String EXCHANGE = "linxiang.events";
    public static final String ORDER_QUEUE = "linxiang.order.create";
    public static final String CACHE_QUEUE = "linxiang.shop.invalidate";
    public static final String DEAD_QUEUE = "linxiang.dead";

    @Bean
    Declarables businessQueues() {
        DirectExchange exchange = new DirectExchange(EXCHANGE);
        Queue dead = QueueBuilder.durable(DEAD_QUEUE).build();
        Queue orders = businessQueue(ORDER_QUEUE);
        Queue cache = businessQueue(CACHE_QUEUE);
        return new Declarables(exchange, dead, orders, cache,
                BindingBuilder.bind(dead).to(exchange).with(DEAD_QUEUE),
                BindingBuilder.bind(orders).to(exchange).with(ORDER_QUEUE),
                BindingBuilder.bind(cache).to(exchange).with(CACHE_QUEUE));
    }

    @Bean
    Jackson2JsonMessageConverter rabbitJson(ObjectMapper mapper) {
        return new Jackson2JsonMessageConverter(mapper);
    }

    private Queue businessQueue(String name) {
        return QueueBuilder.durable(name).deadLetterExchange(EXCHANGE).deadLetterRoutingKey(DEAD_QUEUE).build();
    }
}
