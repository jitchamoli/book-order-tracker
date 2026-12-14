CREATE TABLE book_inventory (
    book_id BIGINT PRIMARY KEY REFERENCES books (id),
    available_quantity INTEGER NOT NULL CHECK (available_quantity >= 0)
);

-- Replace the column so the unnamed V4 check is removed on PostgreSQL and H2.
ALTER TABLE customer_orders RENAME COLUMN status TO initial_status;
ALTER TABLE customer_orders ADD COLUMN status VARCHAR(32);
UPDATE customer_orders SET status = initial_status;
ALTER TABLE customer_orders ALTER COLUMN status SET NOT NULL;
ALTER TABLE customer_orders DROP COLUMN initial_status;
ALTER TABLE customer_orders ADD CONSTRAINT customer_orders_valid_status
    CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED'));
