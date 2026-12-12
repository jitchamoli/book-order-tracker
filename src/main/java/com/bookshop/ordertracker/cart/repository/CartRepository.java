package com.bookshop.ordertracker.cart.repository;

import com.bookshop.ordertracker.cart.domain.CartItem;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class CartRepository {

    private final JdbcClient jdbcClient;

    CartRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<CartItem> findItems(UUID accountId) {
        return jdbcClient.sql("""
                        SELECT b.id AS book_id, b.isbn, b.title, b.price AS unit_price, b.currency, c.quantity
                        FROM cart_items c
                        JOIN books b ON b.id = c.book_id
                        WHERE c.account_id = :accountId
                        ORDER BY b.id
                        """)
                .param("accountId", accountId)
                .query(CartItem.class)
                .list();
    }

    public boolean updateQuantity(UUID accountId, long bookId, int quantity) {
        return jdbcClient.sql("""
                        UPDATE cart_items
                        SET quantity = :quantity
                        WHERE account_id = :accountId AND book_id = :bookId
                        """)
                .param("accountId", accountId)
                .param("bookId", bookId)
                .param("quantity", quantity)
                .update() != 0;
    }

    public long countItems(UUID accountId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM cart_items WHERE account_id = :accountId")
                .param("accountId", accountId)
                .query(Long.class)
                .single();
    }

    public void insert(UUID accountId, long bookId, int quantity) {
        jdbcClient.sql("""
                        INSERT INTO cart_items (account_id, book_id, quantity)
                        VALUES (:accountId, :bookId, :quantity)
                        """)
                .param("accountId", accountId)
                .param("bookId", bookId)
                .param("quantity", quantity)
                .update();
    }

    public void delete(UUID accountId, long bookId) {
        jdbcClient.sql("DELETE FROM cart_items WHERE account_id = :accountId AND book_id = :bookId")
                .param("accountId", accountId)
                .param("bookId", bookId)
                .update();
    }

    public void clear(UUID accountId) {
        jdbcClient.sql("DELETE FROM cart_items WHERE account_id = :accountId")
                .param("accountId", accountId)
                .update();
    }
}
