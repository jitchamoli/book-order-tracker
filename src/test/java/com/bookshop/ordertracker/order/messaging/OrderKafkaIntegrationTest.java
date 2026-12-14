package com.bookshop.ordertracker.order.messaging;

import com.bookshop.ordertracker.BookOrderTrackerApplication;
import com.bookshop.ordertracker.support.CustomerSession;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@EnabledIfSystemProperty(named = "bookshop.kafka.integration", matches = "true")
@ExtendWith(OutputCaptureExtension.class)
class OrderKafkaIntegrationTest {

    private static final String GROUP_ID = "bookshop-order-processing";
    private final String project = "bookshop-it-" + UUID.randomUUID();
    private final String dbPort = System.getProperty("bookshop.integration.db-port", "15432");
    private final String kafkaPort = System.getProperty("bookshop.integration.kafka-port", "19092");

    @Test
    void resumesCheckoutAfterKafkaRestartsAndDeductsStockOnlyOnce(CapturedOutput output) throws Exception {
        String broker = "127.0.0.1:" + kafkaPort;
        compose("up", "-d", "--wait", "--wait-timeout", "90", "db", "kafka");
        try (var context = new SpringApplicationBuilder(BookOrderTrackerApplication.class)
                .profiles("test")
                .run("--spring.datasource.url=jdbc:postgresql://127.0.0.1:" + dbPort + "/bookshop",
                        "--spring.datasource.username=bookshop",
                        "--spring.datasource.password=bookshop-local",
                        "--spring.kafka.bootstrap-servers=" + broker,
                        "--spring.kafka.consumer.group-id=" + GROUP_ID,
                        "--bookshop.order-processing.enabled=true")) {
            var jdbc = context.getBean(JdbcClient.class);
            long bookId = jdbc.sql("""
                    INSERT INTO books (isbn, title, author, price, currency)
                    VALUES ('9780000000033', 'Integration Test Book', 'Test Author', 10.00, 'USD')
                    RETURNING id
                    """).query(Long.class).single();
            jdbc.sql("INSERT INTO book_inventory (book_id, available_quantity) VALUES (:id, 2)")
                    .param("id", bookId).update();

            var mvc = webAppContextSetup((WebApplicationContext) context)
                    .addFilters(context.getBean(FilterChainProxy.class)).build();
            var customer = CustomerSession.signIn(mvc);
            customer.write(put("/api/v1/cart/items/{id}", bookId).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"quantity\":1}"))
                    .andExpect(status().isNoContent());

            compose("stop", "kafka");
            var response = customer.write(post("/api/v1/checkout").header("Idempotency-Key", UUID.randomUUID()))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andReturn().getResponse();
            String location = response.getHeader("Location");
            assertThat(location).startsWith("/api/v1/orders/");
            UUID orderId = UUID.fromString(location.substring("/api/v1/orders/".length()));
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                    assertThat(output).contains("Could not publish an order event. The outbox will retry."));
            assertThat(jdbc.sql("SELECT order_id FROM order_outbox WHERE order_id = :id")
                    .param("id", orderId).query(UUID.class).single()).isEqualTo(orderId);
            assertThat(availableQuantity(jdbc, bookId)).isEqualTo(2);

            compose("up", "-d", "--wait", "--wait-timeout", "90", "kafka");
            await().atMost(Duration.ofSeconds(45)).untilAsserted(() ->
                    customer.perform(get(location)).andExpect(jsonPath("$.status").value("CONFIRMED")));

            UUID invalidId = UUID.randomUUID();
            jdbc.sql("""
                    INSERT INTO customer_orders (id, account_id, idempotency_key, status)
                    SELECT :id, id, :key, 'PENDING' FROM user_accounts WHERE email = :email
                    """).param("id", invalidId).param("key", UUID.randomUUID()).param("email", customer.email()).update();
            verifyDeadLetterAndReplay(broker, invalidId, orderId);
            assertThat(availableQuantity(jdbc, bookId)).isEqualTo(1);
            assertThat(jdbc.sql("SELECT order_id FROM order_outbox WHERE order_id = :id")
                    .param("id", orderId).query(UUID.class).optional()).isEmpty();
        }
    }

    @AfterEach
    void removeTestServices() throws Exception {
        compose("down", "--volumes");
    }

    private static void verifyDeadLetterAndReplay(String broker, UUID invalidId, UUID orderId) throws Exception {
        int partition = 0;
        String invalid = invalidId.toString();
        String id = orderId.toString();
        try (var publisher = new KafkaProducer<>(Map.of("bootstrap.servers", broker, "max.block.ms", 5000),
                     new StringSerializer(), new StringSerializer());
             var admin = Admin.create(Map.of("bootstrap.servers", broker));
             var deadLetters = new KafkaConsumer<>(Map.of("bootstrap.servers", broker, "enable.auto.commit", false),
                     new StringDeserializer(), new StringDeserializer())) {
            publisher.send(new ProducerRecord<>(OrderKafkaConfig.TOPIC, partition, invalid, invalid)).get(15, SECONDS);
            var replay = publisher.send(new ProducerRecord<>(OrderKafkaConfig.TOPIC, partition, id, id))
                    .get(15, SECONDS);
            var source = new TopicPartition(replay.topic(), partition);
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
                OffsetAndMetadata committed = admin.listConsumerGroupOffsets(GROUP_ID)
                        .partitionsToOffsetAndMetadata().get(5, SECONDS).get(source);
                assertThat(committed).isNotNull();
                assertThat(committed.offset()).isGreaterThan(replay.offset());
            });

            var destination = new TopicPartition(OrderKafkaConfig.DEAD_LETTER_TOPIC, partition);
            deadLetters.assign(List.of(destination));
            deadLetters.seekToBeginning(List.of(destination));
            await().pollInSameThread().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                    assertThat(deadLetters.poll(Duration.ofSeconds(1)).records(destination))
                            .anySatisfy(record -> assertThat(record.value()).isEqualTo(invalid)));
        }
    }

    private static int availableQuantity(JdbcClient jdbc, long bookId) {
        return jdbc.sql("SELECT available_quantity FROM book_inventory WHERE book_id = :id")
                .param("id", bookId).query(Integer.class).single();
    }

    private void compose(String... arguments) throws Exception {
        var command = new ArrayList<>(List.of("docker", "compose", "--project-name", project));
        command.addAll(List.of(arguments));
        var builder = new ProcessBuilder(command).inheritIO();
        builder.environment().put("BOOKSHOP_POSTGRES_PORT", dbPort);
        builder.environment().put("BOOKSHOP_KAFKA_PORT", kafkaPort);
        var process = builder.start();
        try {
            assertThat(process.waitFor(100, SECONDS)).as("%s completed", command).isTrue();
            assertThat(process.exitValue()).as("%s exit code", command).isZero();
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }
}
