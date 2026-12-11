WITH subjects (position, name, author) AS (
    VALUES
        (1, 'Astronomy', 'Maya Chen'),
        (2, 'Botany', 'Nina Patel'),
        (3, 'Cooking', 'Alex Rivera'),
        (4, 'Design', 'Sam Brooks'),
        (5, 'Gardening', 'Jo Kim'),
        (6, 'Java', 'Ravi Mehta'),
        (7, 'Music', 'Elena Park'),
        (8, 'Photography', 'Jordan Ellis'),
        (9, 'Statistics', 'Avery Morgan'),
        (10, 'Woodworking', 'Casey Bennett')
), sample_books AS (
    SELECT (subjects.position - 1) * 10 + styles.position - 1 AS book_number,
           format(styles.pattern, subjects.name) AS title,
           subjects.author
    FROM subjects
    CROSS JOIN unnest(ARRAY[
        '%s for Beginners',
        'The Illustrated Guide to %s',
        'A Short History of %s',
        '%s in Practice',
        'The Everyday Guide to %s',
        'First Steps in %s',
        '%s Projects',
        'Understanding %s',
        'An Introduction to %s',
        'A Field Guide to %s'
    ]) WITH ORDINALITY AS styles(pattern, position)
), numbered_books AS (
    SELECT *, '9780001000' || lpad(book_number::text, 2, '0') AS isbn_prefix
    FROM sample_books
)
INSERT INTO books (isbn, title, author, price, currency)
SELECT isbn_prefix || (
           SELECT (10 - sum(substr(isbn_prefix, digit, 1)::integer
                        * CASE WHEN digit % 2 = 0 THEN 3 ELSE 1 END) % 10) % 10
           FROM generate_series(1, 12) AS positions(digit)
       ),
       title, author, 9.99 + (book_number * 7 % 45), 'USD'
FROM numbered_books
ORDER BY book_number
ON CONFLICT (isbn) DO NOTHING;
