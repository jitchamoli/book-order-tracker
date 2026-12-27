package com.bookshop.ordertracker.book.dto;

import com.bookshop.ordertracker.book.domain.Book;

import java.math.BigDecimal;

public record BookResponse(long id, String isbn, String title, String author, BigDecimal price, String currency) {
    public static BookResponse from(Book book) {
        return new BookResponse(book.id(), book.isbn(), book.title(), book.author(), book.price(), book.currency());
    }
}
