package com.bookshop.ordertracker.order.repository;

import com.bookshop.ordertracker.order.domain.Order;
import com.bookshop.ordertracker.order.domain.OrderStatus;
import com.bookshop.ordertracker.order.domain.StockRequest;
import org.springframework.dao.DataRetrievalFailureException;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class OrderRepository {

    private final JdbcClient jdbcClient;
    private final NamedParameterJdbcTemplate jdbcTemplate;

    OrderRepository(JdbcClient jdbcClient, NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcClient = jdbcClient;
        this.jdbcTemplate = jdbcTemplate;
    }

    public Order.Summary insert(UUID orderId, UUID accountId, UUID key, List<Order.Item> items) {
        var summary = insertSummary(orderId, accountId, key);
        var parameters = items.stream()
                .map(item -> new MapSqlParameterSource()
                        .addValue("orderId", orderId)
                        .addValue("bookId", item.bookId())
                        .addValue("isbn", item.isbn())
                        .addValue("title", item.title())
                        .addValue("unitPrice", item.unitPrice())
                        .addValue("currency", item.currency())
                        .addValue("quantity", item.quantity()))
                .toArray(SqlParameterSource[]::new);
        jdbcTemplate.batchUpdate("""
                INSERT INTO order_items (order_id, book_id, isbn, title, unit_price, currency, quantity)
                VALUES (:orderId, :bookId, :isbn, :title, :unitPrice, :currency, :quantity)
                """, parameters);
        return summary;
    }

    private Order.Summary insertSummary(UUID orderId, UUID accountId, UUID key) {
        PreparedStatementCreator insert = connection -> {
            // Request the inserted row through JDBC so Postgres and H2 can both return it.
            var statement = connection.prepareStatement("""
                    INSERT INTO customer_orders (id, account_id, idempotency_key, status)
                    VALUES (?, ?, ?, ?)
                    """, new String[]{"id", "status", "created_at"});
            statement.setObject(1, orderId);
            statement.setObject(2, accountId);
            statement.setObject(3, key);
            statement.setString(4, OrderStatus.PENDING.name());
            return statement;
        };
        return jdbcTemplate.getJdbcOperations().execute(insert, statement -> {
            statement.executeUpdate();
            try (var inserted = statement.getGeneratedKeys()) {
                if (!inserted.next()) {
                    throw new DataRetrievalFailureException("Order insert returned no summary: " + orderId);
                }
                return new Order.Summary(inserted.getObject("id", UUID.class),
                        OrderStatus.valueOf(inserted.getString("status")),
                        inserted.getObject("created_at", OffsetDateTime.class));
            }
        });
    }

    public Optional<Order.Summary> findByKey(UUID accountId, UUID key) {
        return jdbcClient.sql("""
                        SELECT id, status, created_at FROM customer_orders
                        WHERE account_id = :accountId AND idempotency_key = :key
                        """)
                .param("accountId", accountId)
                .param("key", key)
                .query(Order.Summary.class)
                .optional();
    }

    public Optional<Order.Summary> findById(UUID accountId, UUID orderId) {
        return jdbcClient.sql("""
                        SELECT id, status, created_at FROM customer_orders
                        WHERE account_id = :accountId AND id = :orderId
                        """)
                .param("accountId", accountId)
                .param("orderId", orderId)
                .query(Order.Summary.class)
                .optional();
    }

    public List<Order.Item> findItems(UUID accountId, UUID orderId) {
        return jdbcClient.sql("""
                        SELECT i.book_id, i.isbn, i.title, i.unit_price, i.currency, i.quantity
                        FROM order_items i
                        JOIN customer_orders o ON o.id = i.order_id
                        WHERE o.account_id = :accountId AND o.id = :orderId
                        ORDER BY i.book_id
                        """)
                .param("accountId", accountId)
                .param("orderId", orderId)
                .query(Order.Item.class)
                .list();
    }

    public List<Order.Summary> findPage(UUID accountId, long offset, int size) {
        return jdbcClient.sql("""
                        SELECT id, status, created_at FROM customer_orders
                        WHERE account_id = :accountId
                        ORDER BY created_at DESC, id DESC
                        LIMIT :size OFFSET :offset
                        """)
                .param("accountId", accountId)
                .param("size", size)
                .param("offset", offset)
                .query(Order.Summary.class)
                .list();
    }

    public long count(UUID accountId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM customer_orders WHERE account_id = :accountId")
                .param("accountId", accountId)
                .query(Long.class)
                .single();
    }

    public Optional<OrderStatus> lockStatus(UUID orderId) {
        return jdbcClient.sql("SELECT status FROM customer_orders WHERE id = :id FOR UPDATE")
                .param("id", orderId).query(String.class).optional().map(OrderStatus::valueOf);
    }

    public List<StockRequest> findStockRequests(UUID orderId) {
        return jdbcClient.sql("""
                        SELECT book_id, quantity FROM order_items WHERE order_id = :id ORDER BY book_id
                        """)
                .param("id", orderId).query(StockRequest.class).list();
    }

    public void updateStatus(UUID orderId, OrderStatus status) {
        jdbcClient.sql("UPDATE customer_orders SET status = :status WHERE id = :id")
                .param("id", orderId).param("status", status.name()).update();
    }
}
