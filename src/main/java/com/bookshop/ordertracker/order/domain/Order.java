package com.bookshop.ordertracker.order.domain;

import java.util.UUID;

public record Order(UUID id, String productId, int quantity, OrderStatus status) {
}
