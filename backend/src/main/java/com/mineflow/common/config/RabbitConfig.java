package com.mineflow.common.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topology: domain events are published (from the outbox) to a durable topic exchange using the
 * event type as routing key. Each consumer owns a queue with a dead-letter queue; failed messages
 * are retried by the listener container and then dead-lettered (never requeued forever).
 */
@Configuration
public class RabbitConfig {

    public static final String DEAD_LETTER_EXCHANGE = "mineflow.events.dlx";
    public static final String NOTIFICATION_QUEUE = "mineflow.notifications";
    public static final String NOTIFICATION_DLQ = "mineflow.notifications.dlq";

    @Bean
    TopicExchange eventsExchange(MineflowProperties properties) {
        return new TopicExchange(properties.outbox().exchange(), true, false);
    }

    @Bean
    DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    Queue notificationQueue() {
        return QueueBuilder.durable(NOTIFICATION_QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", NOTIFICATION_DLQ)
                .build();
    }

    @Bean
    Queue notificationDeadLetterQueue() {
        return QueueBuilder.durable(NOTIFICATION_DLQ).build();
    }

    @Bean
    Binding notificationBinding(Queue notificationQueue, TopicExchange eventsExchange) {
        return BindingBuilder.bind(notificationQueue).to(eventsExchange).with("#");
    }

    @Bean
    Binding notificationDeadLetterBinding(Queue notificationDeadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(notificationDeadLetterQueue).to(deadLetterExchange).with(NOTIFICATION_DLQ);
    }
}
