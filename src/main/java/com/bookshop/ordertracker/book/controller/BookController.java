package com.bookshop.ordertracker.book.controller;

import com.bookshop.ordertracker.book.domain.Book;
import com.bookshop.ordertracker.book.domain.BookCursor;
import com.bookshop.ordertracker.book.service.BookCatalogService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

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
    @GetMapping(params = "!cursor")
    BookPageResponse listBooks(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        var result = bookCatalogService.listBooks(page, size);
        var items = result.items().stream().map(BookResponse::from).toList();
        return new BookPageResponse(items, result.page(), result.size(), result.totalElements(), result.totalPages());
    }

    @GetMapping(params = {"cursor", "!page"})
    BookSliceResponse listBooksByCursor(
            @RequestParam @Size(max = 1400) String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        var startAfter = cursor.isEmpty() ? Optional.<BookCursor>empty() : Optional.of(decodeCursor(cursor));
        var slice = bookCatalogService.listBooksAfter(startAfter, size);
        var items = slice.items().stream().map(BookResponse::from).toList();
        return new BookSliceResponse(items, encodeCursor(slice.nextCursor()));
    }

    private static BookCursor decodeCursor(String cursor) {
        try {
            var bytes = Base64.getUrlDecoder().decode(cursor);
            var value = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            int separator = value.indexOf('\n');
            if (separator > 0) {
                long id = Long.parseLong(value.substring(0, separator));
                String title = value.substring(separator + 1);
                if (id > 0 && title.indexOf('\0') < 0 && title.codePointCount(0, title.length()) <= 255) {
                    return new BookCursor(title, id);
                }
            }
        } catch (IllegalArgumentException | CharacterCodingException failure) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid book cursor", failure);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid book cursor");
    }

    private static String encodeCursor(BookCursor cursor) {
        if (cursor == null) {
            return null;
        }
        String value = cursor.id() + "\n" + cursor.title();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    record BookPageResponse(List<BookResponse> items, int page, int size, long totalElements, long totalPages) {
    }

    record BookSliceResponse(List<BookResponse> items, String nextCursor) {
    }

    record BookResponse(long id, String isbn, String title, String author, BigDecimal price, String currency) {
        static BookResponse from(Book book) {
            return new BookResponse(book.id(), book.isbn(), book.title(), book.author(), book.price(), book.currency());
        }
    }
}
