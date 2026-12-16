package com.bookshop.ordertracker.order.domain;

public record StockRequest(long bookId, int quantity) {
}
