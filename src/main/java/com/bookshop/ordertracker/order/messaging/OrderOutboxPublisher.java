package com.bookshop.ordertracker.order.messaging;

import com.bookshop.ordertracker.order.repository.OrderOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = "bookshop.order-processing.enabled", havingValue = "true")
class OrderOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderOutboxPublisher.class);
    private static final int MAX_BATCH_SIZE = 25;

    private final OrderOutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transaction;

    OrderOutboxPublisher(OrderOutboxRepository outbox, KafkaTemplate<String, String> kafka,
                         PlatformTransactionManager transactionManager) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelay = 2_000)
    void publishPending() {
        try {
            for (int sent = 0; sent < MAX_BATCH_SIZE; sent++) {
                if (!publishNext()) {
                    return;
                }
            }
        } catch (RuntimeException failure) {
            log.warn("Could not publish an order event. The outbox will retry.", failure);
        }
    }

    boolean publishNext() {
        return Boolean.TRUE.equals(transaction.execute(status -> outbox.lockNext().map(orderId -> {
            // Remove the event only after Kafka acknowledges it. Redelivery after a crash is safe.
            String key = orderId.toString();
            kafka.send(OrderKafkaConfig.TOPIC, key, key).join();
            outbox.remove(orderId);
            return true;
        }).orElse(false)));
    }
}
