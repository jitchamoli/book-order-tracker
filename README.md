# Book Order Tracker

Book Order Tracker is an online bookstore project built with Java 27 and
Spring Boot. Its goal is to let customers browse books, build a cart, check out,
and track each order through fulfillment.

The backend offers a paginated PostgreSQL book catalog, customer registration
and sign-in, and versioned APIs for carts, checkout, and order history. Kafka
processes checkout orders against inventory. A web storefront is planned.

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

## API reference

The [OpenAPI spec](docs/openapi.yaml) documents the books, accounts, cart, and orders
endpoints. In Postman, choose **Import**, select `docs/openapi.yaml`, and import
it as a collection. For signup and sign-in, follow the CSRF and session-cookie
steps in the Accounts API section.

The URL includes the major API version. Compatible additions stay in `v1`.
Breaking contract changes use a new major version.

## Books API

```sh
curl 'http://127.0.0.1:8080/api/v1/books?page=0&size=20'
```

`GET /api/v1/books` returns `items`, `page`, `size`, `totalElements`, and
`totalPages`. Pages start at zero. The default size is 20 and the permitted
range is 1 to 100. Books sort by title, then by ID. A page past the end returns
an empty `items` array, and invalid pagination parameters return `400 Bad Request`.

For sequential browsing, start with `GET /api/v1/books?cursor=&size=20`.
This returns `items` and `nextCursor`. Pass the returned value as `cursor`
to get the next batch. A null `nextCursor` marks the end. Send either
`page` or `cursor` in a request.

Use `GET /api/v1/books/{id}` to fetch a book by its catalog ID. An unknown ID
returns `404 Not Found`.

### Run the catalog performance test

Start the local app and seed the catalog before running the
[`performance/books.jmx`](performance/books.jmx) plan. With
[Apache JMeter 5.6.3](https://jmeter.apache.org/download_jmeter.cgi) on your
path, run these commands from the project root:

```sh
mkdir -p target/jmeter
run_dir=$(mktemp -d target/jmeter/books.XXXXXX)
jmeter -n -t performance/books.jmx -l "$run_dir/results.jtl" \
  -j "$run_dir/jmeter.log" -Jjmeter.reportgenerator.temp_dir="$run_dir/temp" \
  -e -o "$run_dir/report"
open "$run_dir/report/index.html"
```

The one-minute run ramps up to 20 readers over 10 seconds. Each reader pauses
500 ms between requests to `GET /api/v1/books?page=0&size=20`. JMeter records a
failure when the response is anything other than HTTP 200 or contains fewer or
more than 20 books.

Check **Error %**, **95th percentile**, and **Throughput** in the HTML report.
For a quick wiring check, add `-Jthreads=1 -JrampUpSeconds=0 -JdurationSeconds=5`
to the JMeter command.

## Accounts API

Use `http://127.0.0.1:8080` for all requests in Postman so it can keep the
session cookie for the same host.

1. Send `GET /api/v1/auth/csrf`. For the next POST, use the response's
   `headerName` as the header name and `token` as its value.
2. Send `POST /api/v1/auth/register` with a JSON body such as
   `{"email":"reader@example.test","password":"a local test passphrase"}`.
   Passwords must be 15 to 128 characters. The response is `204 No Content`
   for both a new signup and an existing email.
3. Send `POST /api/v1/auth/login` with an **x-www-form-urlencoded** body
   containing `email` and `password`, and the CSRF header from step 1.
   Success returns `204 No Content`. Invalid credentials return `401 Unauthorized`.
4. Send `GET /api/v1/auth/me` to read the signed-in account. It returns
   `id`, `email`, and `createdAt`.
5. Fetch a fresh CSRF token after sign-in. Send it with
   `POST /api/v1/auth/logout` to end the session.

Passwords are stored as salted Argon2id hashes. The local profile permits an
HTTP session cookie for localhost. Use HTTPS for deployments.

## Cart API

Sign in first and keep the session cookie. Use `GET /api/v1/cart` to see your
cart and the current catalog prices. Use `PUT /api/v1/cart/items/{bookId}`
with `{"quantity":2}` to add a book or set its quantity. Use
`DELETE /api/v1/cart/items/{bookId}` to remove it. Send the CSRF header with
both write requests.

A cart supports up to 100 distinct books and 1 to 99 copies of each book.

## Orders API

Use `POST /api/v1/checkout` after adding books to your cart. Send the session
cookie, CSRF header, and a new UUID in the `Idempotency-Key` header. Checkout
saves the order and its unit prices in PostgreSQL, clears the cart, and returns
`202 Accepted` with a `Location` header. Retrying with the same key returns
the original order. Checking out an empty cart with a new key returns `409 Conflict`.

Use `GET /api/v1/orders?page=0&size=20` for your order history, newest first.
Use `GET /api/v1/orders/{id}` for a single order and its items. Both routes
require sign-in, and only the order's owner can retrieve its details.

Checkout replaces the original demo `POST /api/v1/orders` route.

### Process orders locally with Kafka

Run the app once with the default settings to apply the Flyway migrations. Seed
the catalog and then load stock before enabling processing. The seed assigns
five copies to *A Field Guide to Astronomy* and twenty to other seeded books.
Running it again preserves existing inventory counts.

```sh
docker compose exec -T db psql -U bookshop -d bookshop \
  -v ON_ERROR_STOP=1 -f - < scripts/seed-inventory.sql
docker compose up -d --wait kafka
```

Restart the app with `BOOKSHOP_ORDER_PROCESSING_ENABLED=true`. In IntelliJ, set
it in the run configuration's environment variables. If running from the shell:

```sh
BOOKSHOP_ORDER_PROCESSING_ENABLED=true ./mvnw spring-boot:run
```

Checkout writes a pending order and an outbox record in one transaction.
The publisher sends the order ID to `bookshop.orders.placed.v1`; the consumer
then confirms the order and deducts stock, or rejects it when stock is short.
Follow the checkout `Location` to see the result. Previously pending orders
are also queued by the migration. While processing is disabled or Kafka is
unavailable, orders wait in `PENDING`.

The consumer retries temporary database failures. Invalid events go directly
to `bookshop.orders.placed.v1.DLT`, and other processing failures go there
after four retries. After Kafka acknowledges the dead-letter record, the app
logs `Order event sent to dead-letter topic` at ERROR level. Use that log entry
as the alert signal in a deployed environment. Inspect the original event and
exception headers, correct the underlying problem, and replay the event if the
order is still `PENDING`.

### Run the Kafka integration test

With Docker running, run this command from the repo root.

```sh
./mvnw test -Dbookshop.kafka.integration=true -Dtest=OrderKafkaIntegrationTest
```

The test starts its own PostgreSQL and Kafka containers under a separate
Compose project. It checks out during a broker outage, waits for recovery,
then checks dead-letter routing and verifies that replay deducts stock only
once. The test removes its containers and volumes afterward. It uses local
ports 15432 and 19092 by default. Override them with
`-Dbookshop.integration.db-port` and `-Dbookshop.integration.kafka-port` if needed.
