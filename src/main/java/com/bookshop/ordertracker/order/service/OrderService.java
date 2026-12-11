package com.bookshop.ordertracker.order.service;

import com.bookshop.ordertracker.order.domain.Order;
import com.bookshop.ordertracker.order.repository.InMemoryOrderRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class OrderService {

    private final InMemoryOrderRepository orders;

    OrderService(InMemoryOrderRepository orders) {
        this.orders = orders;
    }

    public Order place(String productId, int quantity) {
        var order = new Order(UUID.randomUUID(), productId, quantity, "PENDING");
        orders.save(order);
        return order;
    }

    public Optional<Order> find(UUID id) {
        return orders.findById(id);
    }
}
