package com.bookshop.ordertracker.user.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

public record UserAccount(UUID id, String email, OffsetDateTime createdAt) {
}
