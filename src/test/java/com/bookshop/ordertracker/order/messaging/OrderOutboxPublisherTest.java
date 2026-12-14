package com.bookshop.ordertracker.order.messaging;

import com.bookshop.ordertracker.order.repository.OrderOutboxRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:order-outbox;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
class OrderOutboxPublisherTest {

    @Test
    void keepsTheEventUntilKafkaAcknowledgesIt(@Autowired JdbcClient jdbc,
                                               @Autowired OrderOutboxRepository outbox,
                                               @Autowired PlatformTransactionManager transactions) {
        UUID account = UUID.randomUUID();
        UUID order = UUID.randomUUID();
        jdbc.sql("INSERT INTO user_accounts (id, email, password_hash) VALUES (:id, :email, 'fixture')")
                .param("id", account).param("email", account + "@example.test").update();
        jdbc.sql("""
                INSERT INTO customer_orders (id, account_id, idempotency_key, status)
                VALUES (:id, :account, :key, 'PENDING')
                """).param("id", order).param("account", account).param("key", UUID.randomUUID()).update();
        outbox.enqueue(order);

        KafkaTemplate<String, String> kafka = mock();
        String key = order.toString();
        when(kafka.send(OrderKafkaConfig.TOPIC, key, key))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")))
                .thenReturn(CompletableFuture.completedFuture(null));
        var publisher = new OrderOutboxPublisher(outbox, kafka, transactions);

        assertThatThrownBy(publisher::publishNext).isInstanceOf(CompletionException.class);
        assertThat(jdbc.sql("SELECT order_id FROM order_outbox").query(UUID.class).list()).containsExactly(order);
        assertThat(publisher.publishNext()).isTrue();
        assertThat(publisher.publishNext()).isFalse();
        verify(kafka, times(2)).send(OrderKafkaConfig.TOPIC, key, key);
    }
}
