package com.bookshop.ordertracker.order.messaging;

import com.bookshop.ordertracker.order.service.OrderProcessingService.InvalidOrderException;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedRuntimeException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerAwareRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.backoff.FixedBackOff;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "bookshop.order-processing.enabled", havingValue = "true")
@EnableScheduling
class OrderKafkaConfig {

    private static final Logger log = LoggerFactory.getLogger(OrderKafkaConfig.class);
    static final String TOPIC = "bookshop.orders.placed.v1";
    static final String DEAD_LETTER_TOPIC = TOPIC + ".DLT";
    private static final int PARTITIONS = 3;
    private static final long RETRY_INTERVAL_MS = 2_000;

    @Bean
    NewTopic orderPlacedTopic() {
        return TopicBuilder.name(TOPIC).partitions(PARTITIONS).build();
    }

    @Bean
    NewTopic orderPlacedDeadLetterTopic() {
        return TopicBuilder.name(DEAD_LETTER_TOPIC).partitions(PARTITIONS).build();
    }

    @Bean
    DefaultErrorHandler orderProcessingErrorHandler(KafkaTemplate<String, String> kafka) {
        var deadLetterPublisher = new DeadLetterPublishingRecoverer(kafka,
                (record, failure) -> new TopicPartition(DEAD_LETTER_TOPIC, record.partition()));
        deadLetterPublisher.setFailIfSendResultIsError(true);

        ConsumerAwareRecordRecoverer recoverer = (record, consumer, failure) -> {
            deadLetterPublisher.accept(record, consumer, failure);
            log.error("Order event sent to dead-letter topic {} from {}-{} at offset {}",
                    DEAD_LETTER_TOPIC, record.topic(), record.partition(), record.offset(), failure);
        };
        var handler = new DefaultErrorHandler(recoverer, new FixedBackOff(RETRY_INTERVAL_MS, 4));
        handler.setBackOffFunction((record, failure) -> isDatabaseOutage(failure)
                ? new FixedBackOff(RETRY_INTERVAL_MS, FixedBackOff.UNLIMITED_ATTEMPTS)
                : null);
        handler.addNotRetryableExceptions(IllegalArgumentException.class, InvalidOrderException.class);
        return handler;
    }

    private static boolean isDatabaseOutage(Exception failure) {
        return failure instanceof NestedRuntimeException nested
                && (nested.contains(TransientDataAccessException.class)
                || nested.contains(DataAccessResourceFailureException.class)
                || nested.contains(CannotCreateTransactionException.class));
    }
}
