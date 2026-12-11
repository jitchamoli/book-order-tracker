package com.example.bookordertracker.order;

import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
class OrderService {

    private final ConcurrentMap<UUID, Order> orders = new ConcurrentHashMap<>();

    Order place(String productId, int quantity) {
        var order = new Order(UUID.randomUUID(), productId, quantity, "PENDING");
        orders.put(order.id(), order);
        return order;
    }

    Optional<Order> find(UUID id) {
        return Optional.ofNullable(orders.get(id));
    }
}
