# Book Order Tracker

A Spring Boot application for tracking bookstore orders.

## Run locally

Use JDK 27. The Maven Wrapper provides Maven.

```sh
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```

The `local` profile binds the app to `127.0.0.1:8080`.

Run the tests with `./mvnw test`. The Spring integration tests activate the
`test` profile automatically. It uses an ephemeral port when an embedded server
is started.

In your IDE, import the project from `pom.xml` and select JDK 27 for the
project and Maven runner. In the run configuration for
`BookOrderTrackerApplication`, set `SPRING_PROFILES_ACTIVE=local`.
Use the Maven `test` goal from the IDE to run the suite with the Mockito agent.

## Orders API

The URL includes the major API version. Compatible additions stay in `v1`.
Breaking contract changes use a new major version.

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
