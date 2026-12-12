CREATE TABLE cart_items (
    account_id UUID NOT NULL REFERENCES user_accounts (id),
    book_id BIGINT NOT NULL REFERENCES books (id),
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    PRIMARY KEY (account_id, book_id)
);

CREATE INDEX cart_items_book_id_idx ON cart_items (book_id);
