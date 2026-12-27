package com.bookshop.ordertracker.book.dto;

import java.util.List;

public record BookSliceResponse(List<BookResponse> items, String nextCursor) {
}
