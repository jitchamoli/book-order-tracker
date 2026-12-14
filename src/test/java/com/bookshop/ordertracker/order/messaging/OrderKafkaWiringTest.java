package com.bookshop.ordertracker.order.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "bookshop.order-processing.enabled=true",
        "spring.kafka.admin.auto-create=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.datasource.url=jdbc:h2:mem:kafka-wiring;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
class OrderKafkaWiringTest {

    @Test
    void registersTheOrderListenerAndPublisher(@Autowired KafkaListenerEndpointRegistry listeners,
                                               @Autowired OrderOutboxPublisher publisher) {
        assertThat(listeners.getListenerContainers()).singleElement().satisfies(listener ->
                assertThat(listener.getContainerProperties().getTopics()).containsExactly(OrderKafkaConfig.TOPIC));
        assertThat(publisher.publishNext()).isFalse();
    }
}
