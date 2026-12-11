package com.bookshop.ordertracker.order.repository;

import com.bookshop.ordertracker.order.domain.Order;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Repository
public class InMemoryOrderRepository {

    private final ConcurrentMap<UUID, Order> ordersById = new ConcurrentHashMap<>();

    public void save(Order order) {
        ordersById.put(order.id(), order);
    }

    public Optional<Order> findById(UUID id) {
        return Optional.ofNullable(ordersById.get(id));
    }
}
