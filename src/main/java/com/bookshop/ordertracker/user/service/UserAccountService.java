package com.bookshop.ordertracker.user.service;

import com.bookshop.ordertracker.user.domain.UserAccount;
import com.bookshop.ordertracker.user.repository.UserAccountRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserAccountService implements UserDetailsService {

    private final UserAccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;

    UserAccountService(UserAccountRepository accountRepository, PasswordEncoder passwordEncoder) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public void register(String email, String password) {
        String passwordHash = passwordEncoder.encode(password);
        accountRepository.insertIfAbsent(UUID.randomUUID(), normalizeEmail(email), passwordHash);
    }

    public Optional<UserAccount> findAccount(String email) {
        return accountRepository.findByEmail(email);
    }

    public UUID requireAccountId(String email) {
        return findAccount(email).map(UserAccount::id)
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID lockAccountId(String email) {
        return accountRepository.lockIdByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        String email = normalizeEmail(username);
        String passwordHash = accountRepository.findPasswordHash(email)
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
        return User.withUsername(email).password(passwordHash).roles("CUSTOMER").build();
    }

    private static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
