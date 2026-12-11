package com.example.bookordertracker.order;

import java.util.UUID;

record Order(UUID id, String productId, int quantity, String status) {
}
