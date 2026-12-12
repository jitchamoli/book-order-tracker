package com.bookshop.ordertracker.user.repository;

import com.bookshop.ordertracker.user.domain.UserAccount;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class UserAccountRepository {

    private final JdbcClient jdbcClient;

    UserAccountRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void insertIfAbsent(UUID id, String email, String passwordHash) {
        jdbcClient.sql("""
                        INSERT INTO user_accounts (id, email, password_hash)
                        VALUES (:id, :email, :passwordHash)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", id)
                .param("email", email)
                .param("passwordHash", passwordHash)
                .update();
    }

    public Optional<String> findPasswordHash(String email) {
        return jdbcClient.sql("SELECT password_hash FROM user_accounts WHERE email = :email")
                .param("email", email)
                .query(String.class)
                .optional();
    }

    public Optional<UserAccount> findByEmail(String email) {
        return jdbcClient.sql("SELECT id, email, created_at FROM user_accounts WHERE email = :email")
                .param("email", email)
                .query(UserAccount.class)
                .optional();
    }

    public Optional<UUID> lockIdByEmail(String email) {
        return jdbcClient.sql("SELECT id FROM user_accounts WHERE email = :email FOR UPDATE")
                .param("email", email)
                .query(UUID.class)
                .optional();
    }
}
