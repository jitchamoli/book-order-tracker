package com.bookshop.ordertracker.book.repository;

import com.bookshop.ordertracker.book.domain.Book;
import com.bookshop.ordertracker.book.domain.BookCursor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class BookRepository {

    private final JdbcClient jdbcClient;

    BookRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<Book> findById(long id) {
        return jdbcClient.sql("SELECT id, isbn, title, author, price, currency FROM books WHERE id = :id")
                .param("id", id)
                .query(Book.class)
                .optional();
    }

    public List<Book> findPage(long offset, int size) {
        return jdbcClient.sql("""
                        SELECT id, isbn, title, author, price, currency
                        FROM books
                        ORDER BY title, id
                        LIMIT :size OFFSET :offset
                        """)
                .param("size", size)
                .param("offset", offset)
                .query(Book.class)
                .list();
    }

    public List<Book> findAfter(BookCursor cursor, int size) {
        return jdbcClient.sql("""
                        SELECT id, isbn, title, author, price, currency
                        FROM books
                        WHERE (title, id) > (:title, :id)
                        ORDER BY title, id
                        LIMIT :size
                        """)
                .param("title", cursor.title())
                .param("id", cursor.id())
                .param("size", size)
                .query(Book.class)
                .list();
    }

    public long count() {
        return jdbcClient.sql("SELECT COUNT(*) FROM books").query(Long.class).single();
    }
}
