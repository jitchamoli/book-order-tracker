package com.bookshop.ordertracker.order.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.FixedBackOff;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "bookshop.order-processing.enabled", havingValue = "true")
@EnableScheduling
class OrderKafkaConfig {

    static final String TOPIC = "bookshop.orders.placed.v1";

    @Bean
    NewTopic orderPlacedTopic() {
        return TopicBuilder.name(TOPIC).partitions(3).build();
    }

    @Bean
    DefaultErrorHandler orderProcessingErrorHandler() {
        var handler = new DefaultErrorHandler(new FixedBackOff(2_000, FixedBackOff.UNLIMITED_ATTEMPTS));
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }
}
