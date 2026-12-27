package com.bookshop.ordertracker.book.dto;

import java.util.List;

public record BookPageResponse(List<BookResponse> items, int page, int size, long totalElements, long totalPages) {
}
