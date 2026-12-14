CREATE TABLE order_outbox (
    order_id UUID PRIMARY KEY REFERENCES customer_orders (id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX order_outbox_pending_idx ON order_outbox (created_at, order_id);

INSERT INTO order_outbox (order_id, created_at)
SELECT id, created_at FROM customer_orders WHERE status = 'PENDING';
