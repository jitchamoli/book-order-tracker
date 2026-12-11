package com.bookshop.ordertracker.order.controller;

import com.bookshop.ordertracker.order.domain.Order;
import com.bookshop.ordertracker.order.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(OrderController.ORDERS)
class OrderController {

    static final String ORDERS = "/api/v1/orders";

    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping
    ResponseEntity<OrderResponse> place(@Valid @RequestBody PlaceOrderRequest request) {
        Order order = orders.place(request.productId(), request.quantity());
        return ResponseEntity.accepted()
                .header(HttpHeaders.LOCATION, ORDERS + "/" + order.id())
                .body(OrderResponse.from(order));
    }

    @GetMapping("/{id}")
    ResponseEntity<OrderResponse> find(@PathVariable UUID id) {
        return ResponseEntity.of(orders.find(id).map(OrderResponse::from));
    }

    record PlaceOrderRequest(@NotBlank String productId, @Positive int quantity) {
    }

    record OrderResponse(UUID id, String productId, int quantity, String status) {
        static OrderResponse from(Order order) {
            return new OrderResponse(order.id(), order.productId(), order.quantity(), order.status());
        }
    }
}
