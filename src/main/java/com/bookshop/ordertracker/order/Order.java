package com.bookshop.ordertracker.order;

import java.util.UUID;

record Order(UUID id, String productId, int quantity, String status) {
}
