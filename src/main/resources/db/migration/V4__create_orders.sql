CREATE TABLE customer_orders (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES user_accounts (id),
    idempotency_key UUID NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('PENDING')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (account_id, idempotency_key)
);

CREATE INDEX customer_orders_history_idx ON customer_orders (account_id, created_at DESC, id DESC);

CREATE TABLE order_items (
    order_id UUID NOT NULL REFERENCES customer_orders (id),
    book_id BIGINT NOT NULL,
    isbn VARCHAR(13) NOT NULL,
    title VARCHAR(255) NOT NULL,
    unit_price NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0),
    currency VARCHAR(3) NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    PRIMARY KEY (order_id, book_id)
);
