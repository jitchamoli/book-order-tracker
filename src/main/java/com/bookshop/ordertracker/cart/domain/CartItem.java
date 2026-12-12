package com.bookshop.ordertracker.cart.domain;

import java.math.BigDecimal;

public record CartItem(long bookId, String isbn, String title, BigDecimal unitPrice, String currency, int quantity) {
}
