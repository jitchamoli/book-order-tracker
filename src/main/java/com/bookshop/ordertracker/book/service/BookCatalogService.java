package com.bookshop.ordertracker.book.service;

import com.bookshop.ordertracker.book.domain.Book;
import com.bookshop.ordertracker.book.domain.BookCursor;
import com.bookshop.ordertracker.book.repository.BookRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class BookCatalogService {

    private final BookRepository bookRepository;

    BookCatalogService(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    public Optional<Book> findBook(long id) {
        return bookRepository.findById(id);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BookPage listBooks(int page, int size) {
        long offset = (long) page * size;
        var books = bookRepository.findPage(offset, size);
        long totalElements = bookRepository.count();
        return new BookPage(books, page, size, totalElements, Math.ceilDiv(totalElements, size));
    }

    public record BookPage(List<Book> items, int page, int size, long totalElements, long totalPages) {
    }

    public BookSlice listBooksAfter(Optional<BookCursor> cursor, int size) {
        var books = cursor.map(value -> bookRepository.findAfter(value, size + 1))
                .orElseGet(() -> bookRepository.findPage(0, size + 1));
        if (books.size() <= size) {
            return new BookSlice(books, null);
        }

        var items = books.subList(0, size);
        var last = items.getLast();
        return new BookSlice(items, new BookCursor(last.title(), last.id()));
    }

    public record BookSlice(List<Book> items, BookCursor nextCursor) {
    }
}
