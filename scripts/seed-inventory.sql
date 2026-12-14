INSERT INTO book_inventory (book_id, available_quantity)
SELECT id, CASE WHEN isbn = '9780001000094' THEN 5 ELSE 20 END
FROM books
ON CONFLICT (book_id) DO NOTHING;
