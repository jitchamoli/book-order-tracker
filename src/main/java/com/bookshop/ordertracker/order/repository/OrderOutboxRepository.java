package com.bookshop.ordertracker.order.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class OrderOutboxRepository {

    private final JdbcClient jdbc;

    OrderOutboxRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void enqueue(UUID orderId) {
        jdbc.sql("INSERT INTO order_outbox (order_id) VALUES (:orderId)")
                .param("orderId", orderId).update();
    }

    public Optional<UUID> lockNext() {
        return jdbc.sql("""
                SELECT order_id FROM order_outbox
                ORDER BY created_at, order_id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """).query(UUID.class).optional();
    }

    public void remove(UUID orderId) {
        jdbc.sql("DELETE FROM order_outbox WHERE order_id = :orderId")
                .param("orderId", orderId).update();
    }
}
