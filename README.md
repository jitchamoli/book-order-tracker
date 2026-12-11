# Book Order Tracker

Book Order Tracker is an online bookstore project built with Java 27 and
Spring Boot. Its goal is to let customers browse books, build a cart, check out,
and track each order through fulfillment.

The backend currently offers a paginated PostgreSQL book catalog and versioned
APIs to place and retrieve orders. Orders are currently stored in memory.
Planned work includes customer accounts, a cart and checkout flow, Kafka-based
order processing, a web storefront, and JMeter load tests.

## Run locally

Use JDK 27 and Docker Compose. The Maven Wrapper provides Maven.

```sh
docker compose up -d --wait db
./mvnw spring-boot:run
```

When no explicit profile is set, Spring Boot uses `local`. It binds the app to
`127.0.0.1:8080` and connects to the PostgreSQL container on port 5432. Flyway
creates the catalog schema at startup.

Run the tests with `./mvnw test`. The Spring integration tests activate the
`test` profile automatically. It uses an ephemeral port when an embedded server
is started.

In your IDE, import the project from `pom.xml` and select JDK 27 for the
project and Maven runner. Run `BookOrderTrackerApplication` after PostgreSQL
is ready.
Use the Maven `test` goal from the IDE to run the suite with the Mockito agent.

### Seed the local catalog

The catalog starts empty. Once Spring Boot has started with the `local` profile
and Flyway has created the `books` table, open a second terminal in the project
root and run [`scripts/seed-books.sql`](scripts/seed-books.sql).

```sh
docker compose exec -T db psql -U bookshop -d bookshop \
  -v ON_ERROR_STOP=1 -f - < scripts/seed-books.sql
```

The script loads 100 fictional books on an empty catalog. You can rerun it
safely because it skips existing ISBNs.

## Books API

The URL includes the major API version. Compatible additions stay in `v1`.
Breaking contract changes use a new major version.

```sh
curl 'http://127.0.0.1:8080/api/v1/books?page=0&size=20'
```

`GET /api/v1/books` returns `items`, `page`, `size`, `totalElements`, and
`totalPages`. Pages start at zero. The default size is 20 and the permitted
range is 1 to 100. Books sort by title, then by ID. A page past the end returns
an empty `items` array, and invalid pagination parameters return `400 Bad Request`.

## Orders API

```sh
curl -i http://localhost:8080/api/v1/orders \
  -H 'Content-Type: application/json' \
  -d '{"productId":"BOOK-002","quantity":2}'
```

The response is `202 Accepted` with the order ID, product ID, quantity, and
`PENDING` status. Send a GET request to the path in the `Location` header to
retrieve the order. Invalid input returns `400 Bad Request`. A valid UUID that
doesn't identify an order returns `404 Not Found`.

Orders are stored in memory and cleared when the app restarts.
