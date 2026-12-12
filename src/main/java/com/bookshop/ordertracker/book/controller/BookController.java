package com.bookshop.ordertracker.book.controller;

import com.bookshop.ordertracker.book.domain.Book;
import com.bookshop.ordertracker.book.service.BookCatalogService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/books")
class BookController {

    private final BookCatalogService bookCatalogService;

    BookController(BookCatalogService bookCatalogService) {
        this.bookCatalogService = bookCatalogService;
    }

    // Use the same catalog fields and price as the list endpoint.
    @GetMapping("/{id}")
    ResponseEntity<BookResponse> getBook(@PathVariable @Positive long id) {
        return ResponseEntity.of(bookCatalogService.findBook(id).map(BookResponse::from));
    }

    // Return zero-based pages with totals from the same database snapshot.
    @GetMapping
    BookPageResponse listBooks(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        var result = bookCatalogService.listBooks(page, size);
        var items = result.items().stream().map(BookResponse::from).toList();
        return new BookPageResponse(items, result.page(), result.size(), result.totalElements(), result.totalPages());
    }

    record BookPageResponse(List<BookResponse> items, int page, int size, long totalElements, long totalPages) {
    }

    record BookResponse(long id, String isbn, String title, String author, BigDecimal price, String currency) {
        static BookResponse from(Book book) {
            return new BookResponse(book.id(), book.isbn(), book.title(), book.author(), book.price(), book.currency());
        }
    }
}
