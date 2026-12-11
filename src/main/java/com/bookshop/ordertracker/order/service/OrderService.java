package com.bookshop.ordertracker.order.service;

import com.bookshop.ordertracker.order.domain.Order;
import com.bookshop.ordertracker.order.domain.OrderStatus;
import com.bookshop.ordertracker.order.repository.InMemoryOrderRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class OrderService {

    private final InMemoryOrderRepository orderRepository;

    OrderService(InMemoryOrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public Order placeOrder(String productId, int quantity) {
        var order = new Order(UUID.randomUUID(), productId, quantity, OrderStatus.PENDING);
        orderRepository.save(order);
        return order;
    }

    public Optional<Order> findOrder(UUID id) {
        return orderRepository.findById(id);
    }
}
