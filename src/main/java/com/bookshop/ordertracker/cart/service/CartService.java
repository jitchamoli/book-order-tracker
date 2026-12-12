package com.bookshop.ordertracker.cart.service;

import com.bookshop.ordertracker.book.service.BookCatalogService;
import com.bookshop.ordertracker.cart.domain.CartItem;
import com.bookshop.ordertracker.cart.repository.CartRepository;
import com.bookshop.ordertracker.user.service.UserAccountService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class CartService {

    private static final int MAX_DISTINCT_BOOKS = 100;

    private final CartRepository cartRepository;
    private final BookCatalogService bookCatalogService;
    private final UserAccountService accountService;

    CartService(CartRepository cartRepository, BookCatalogService bookCatalogService, UserAccountService accountService) {
        this.cartRepository = cartRepository;
        this.bookCatalogService = bookCatalogService;
        this.accountService = accountService;
    }

    public List<CartItem> findItems(String email) {
        return cartRepository.findItems(accountService.requireAccountId(email));
    }

    @Transactional
    public UpdateResult setQuantity(String email, long bookId, int quantity) {
        // Cart writes for this customer share the same database row lock.
        var accountId = accountService.lockAccountId(email);
        if (cartRepository.updateQuantity(accountId, bookId, quantity)) {
            return UpdateResult.SAVED;
        }
        if (bookCatalogService.findBook(bookId).isEmpty()) {
            return UpdateResult.BOOK_NOT_FOUND;
        }
        if (cartRepository.countItems(accountId) >= MAX_DISTINCT_BOOKS) {
            return UpdateResult.CART_FULL;
        }
        cartRepository.insert(accountId, bookId, quantity);
        return UpdateResult.SAVED;
    }

    @Transactional
    public void removeItem(String email, long bookId) {
        cartRepository.delete(accountService.lockAccountId(email), bookId);
    }

    // Checkout holds the account lock and owns the transaction that commits this change.
    @Transactional(propagation = Propagation.MANDATORY)
    public List<CartItem> takeItemsForCheckout(UUID accountId) {
        var items = cartRepository.findItems(accountId);
        if (!items.isEmpty()) {
            cartRepository.clear(accountId);
        }
        return items;
    }

    public enum UpdateResult {
        SAVED, BOOK_NOT_FOUND, CART_FULL
    }
}
