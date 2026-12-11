# Book Order Tracker

A Spring Boot application for tracking bookstore orders.

## Run locally

Use JDK 27. The Maven Wrapper provides Maven.

```sh
./mvnw spring-boot:run
```

The app listens on port 8080.

Run the tests with `./mvnw test`.

In your IDE, import the project from `pom.xml` and select JDK 27 for the
project and Maven runner. Run `BookOrderTrackerApplication` to start the app.
Use the Maven `test` goal from the IDE to run the suite with the Mockito agent.
