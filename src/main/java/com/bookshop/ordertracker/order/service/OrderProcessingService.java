package com.bookshop.ordertracker.order.service;

import com.bookshop.ordertracker.inventory.repository.InventoryRepository;
import com.bookshop.ordertracker.order.domain.OrderStatus;
import com.bookshop.ordertracker.order.repository.OrderRepository;
import com.bookshop.ordertracker.order.repository.OrderRepository.StockRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OrderProcessingService {

    private final OrderRepository orders;
    private final InventoryRepository inventory;

    OrderProcessingService(OrderRepository orders, InventoryRepository inventory) {
        this.orders = orders;
        this.inventory = inventory;
    }

    @Transactional
    public void process(UUID orderId) {
        // Serialize redelivery for this order so only one transaction can deduct stock.
        if (orders.lockStatus(orderId).orElse(null) != OrderStatus.PENDING) {
            return;
        }
        var items = orders.findStockRequests(orderId);
        if (items.isEmpty()) {
            throw new InvalidOrderException("Pending order has no items: " + orderId);
        }

        // Lock inventory in book ID order so overlapping carts acquire locks consistently.
        var stock = inventory.lockAvailableQuantities(items.stream().map(StockRequest::bookId).toList());
        boolean available = items.stream().allMatch(item -> stock.getOrDefault(item.bookId(), 0) >= item.quantity());
        if (available) {
            items.forEach(item -> inventory.deduct(item.bookId(), item.quantity()));
        }
        orders.updateStatus(orderId, available ? OrderStatus.CONFIRMED : OrderStatus.REJECTED);
    }

    public static class InvalidOrderException extends RuntimeException {
        InvalidOrderException(String message) {
            super(message);
        }
    }
}
