package com.bookshop.ordertracker.order.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record Order(UUID id, OrderStatus status, OffsetDateTime createdAt, List<Item> items) {

    public record Item(long bookId, String isbn, String title, BigDecimal unitPrice, String currency, int quantity) {
    }

    public record Summary(UUID id, OrderStatus status, OffsetDateTime createdAt) {
    }
}
