package com.bookshop.ordertracker.inventory.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Repository
public class InventoryRepository {

    private final JdbcClient jdbc;

    InventoryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Map<Long, Integer> lockAvailableQuantities(List<Long> bookIds) {
        return jdbc.sql("""
                        SELECT book_id, available_quantity FROM book_inventory
                        WHERE book_id IN (:ids)
                        ORDER BY book_id
                        FOR UPDATE
                        """)
                .param("ids", bookIds)
                .query((row, index) -> Map.entry(row.getLong("book_id"), row.getInt("available_quantity")))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public void deduct(long bookId, int quantity) {
        jdbc.sql("""
                UPDATE book_inventory SET available_quantity = available_quantity - :quantity
                WHERE book_id = :bookId
                """).param("bookId", bookId).param("quantity", quantity).update();
    }
}
