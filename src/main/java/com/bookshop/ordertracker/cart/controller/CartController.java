package com.bookshop.ordertracker.cart.controller;

import com.bookshop.ordertracker.cart.domain.CartItem;
import com.bookshop.ordertracker.cart.service.CartService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/cart")
class CartController {

    private final CartService cartService;

    CartController(CartService cartService) {
        this.cartService = cartService;
    }

    // Read the cart for the signed-in customer, using current catalog prices.
    @GetMapping
    CartResponse getCart(Principal principal) {
        return new CartResponse(cartService.findItems(principal.getName()));
    }

    // Set the exact quantity so retrying a PUT cannot add extra copies.
    @PutMapping("/items/{bookId}")
    ResponseEntity<Void> setQuantity(Principal principal, @PathVariable @Positive long bookId,
                                     @Valid @RequestBody QuantityRequest request) {
        return switch (cartService.setQuantity(principal.getName(), bookId, request.quantity())) {
            case SAVED -> ResponseEntity.noContent().build();
            case BOOK_NOT_FOUND -> ResponseEntity.notFound().build();
            case CART_FULL -> ResponseEntity.status(HttpStatus.CONFLICT).build();
        };
    }

    // An item that is already absent also satisfies the delete request.
    @DeleteMapping("/items/{bookId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeItem(Principal principal, @PathVariable @Positive long bookId) {
        cartService.removeItem(principal.getName(), bookId);
    }

    record CartResponse(List<CartItem> items) {
    }

    record QuantityRequest(@Min(1) @Max(99) int quantity) {
    }
}
