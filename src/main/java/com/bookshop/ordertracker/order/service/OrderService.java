package com.bookshop.ordertracker.order.service;

import com.bookshop.ordertracker.cart.service.CartService;
import com.bookshop.ordertracker.order.domain.Order;
import com.bookshop.ordertracker.order.repository.OrderOutboxRepository;
import com.bookshop.ordertracker.order.repository.OrderRepository;
import com.bookshop.ordertracker.user.service.UserAccountService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderOutboxRepository outbox;
    private final CartService cartService;
    private final UserAccountService accountService;

    OrderService(OrderRepository orderRepository, OrderOutboxRepository outbox,
                 CartService cartService, UserAccountService accountService) {
        this.orderRepository = orderRepository;
        this.outbox = outbox;
        this.cartService = cartService;
        this.accountService = accountService;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<Order> checkout(String email, UUID idempotencyKey) {
        var accountId = accountService.lockAccountId(email);
        // Check the key before reading the cart, which may now contain a new purchase.
        var previousOrder = orderRepository.findByKey(accountId, idempotencyKey);
        if (previousOrder.isPresent()) {
            return previousOrder.map(summary -> orderWithItems(accountId, summary));
        }

        var cartItems = cartService.takeItemsForCheckout(accountId);
        if (cartItems.isEmpty()) {
            return Optional.empty();
        }
        var items = cartItems.stream()
                .map(item -> new Order.Item(item.bookId(), item.isbn(), item.title(),
                        item.unitPrice(), item.currency(), item.quantity()))
                .toList();
        var orderId = UUID.randomUUID();
        orderRepository.insert(orderId, accountId, idempotencyKey, items);
        outbox.enqueue(orderId);
        var summary = orderRepository.findById(accountId, orderId).orElseThrow();
        return Optional.of(new Order(summary.id(), summary.status(), summary.createdAt(), items));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Order> findOrder(String email, UUID orderId) {
        var accountId = accountService.requireAccountId(email);
        return orderRepository.findById(accountId, orderId)
                .map(summary -> orderWithItems(accountId, summary));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OrderPage listOrders(String email, int page, int size) {
        var accountId = accountService.requireAccountId(email);
        var orders = orderRepository.findPage(accountId, (long) page * size, size);
        long totalElements = orderRepository.count(accountId);
        return new OrderPage(orders, page, size, totalElements, Math.ceilDiv(totalElements, size));
    }

    private Order orderWithItems(UUID accountId, Order.Summary summary) {
        return new Order(summary.id(), summary.status(), summary.createdAt(),
                orderRepository.findItems(accountId, summary.id()));
    }

    public record OrderPage(List<Order.Summary> items, int page, int size, long totalElements, long totalPages) {
    }
}
