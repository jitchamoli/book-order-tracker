package com.bookshop.ordertracker.order.controller;

import com.bookshop.ordertracker.order.domain.Order;
import com.bookshop.ordertracker.order.service.OrderService;
import com.bookshop.ordertracker.order.service.OrderService.OrderPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
class OrderController {

    private final OrderService orderService;

    OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    // Accept checkout and point the customer to the pending order.
    @PostMapping("/checkout")
    ResponseEntity<Order> checkout(Principal principal, @RequestHeader("Idempotency-Key") UUID key) {
        return orderService.checkout(principal.getName(), key)
                .map(order -> ResponseEntity.accepted()
                        .header(HttpHeaders.LOCATION, "/api/v1/orders/" + order.id())
                        .body(order))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.CONFLICT).build());
    }

    // Return a page of summaries without loading every order's items.
    @GetMapping("/orders")
    OrderPage listOrders(Principal principal,
                         @RequestParam(defaultValue = "0") @Min(0) int page,
                         @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return orderService.listOrders(principal.getName(), page, size);
    }

    // Treat an order outside this customer's account as a missing order.
    @GetMapping("/orders/{id}")
    ResponseEntity<Order> getOrder(Principal principal, @PathVariable UUID id) {
        return ResponseEntity.of(orderService.findOrder(principal.getName(), id));
    }
}
