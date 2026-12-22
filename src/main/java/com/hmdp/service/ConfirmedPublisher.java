package com.hmdp.service;

import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static com.hmdp.config.OrderMessaging.EXCHANGE;

@Component
public class ConfirmedPublisher {
    private final RabbitTemplate rabbit;

    public ConfirmedPublisher(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    public void send(String route, Object payload) {
        CorrelationData publication = new CorrelationData(UUID.randomUUID().toString());
        rabbit.convertAndSend(EXCHANGE, route, payload, publication);
        try {
            if (!publication.getFuture().get(3, TimeUnit.SECONDS).isAck() ||
                    publication.getReturnedMessage() != null) {
                throw new IllegalStateException("RabbitMQ did not route message to " + route);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted waiting for RabbitMQ", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("RabbitMQ confirmation failed for " + route, e);
        }
    }
}
