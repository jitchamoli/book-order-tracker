package com.bookshop.ordertracker.order.messaging;

import com.bookshop.ordertracker.order.service.OrderProcessingService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@ConditionalOnProperty(name = "bookshop.order-processing.enabled", havingValue = "true")
class OrderPlacedListener {

    private final OrderProcessingService orderProcessor;

    OrderPlacedListener(OrderProcessingService orderProcessor) {
        this.orderProcessor = orderProcessor;
    }

    @KafkaListener(topics = OrderKafkaConfig.TOPIC)
    void receive(String orderId) {
        orderProcessor.process(UUID.fromString(orderId));
    }
}
