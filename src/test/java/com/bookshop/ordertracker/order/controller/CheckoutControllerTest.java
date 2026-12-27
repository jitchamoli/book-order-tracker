package com.bookshop.ordertracker.order.controller;

import com.jayway.jsonpath.JsonPath;
import com.bookshop.ordertracker.support.CustomerSession;
import com.bookshop.ordertracker.order.service.OrderProcessingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:checkout;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@Sql(statements = """
        INSERT INTO books (isbn, title, author, price, currency)
        VALUES ('9780000000033', 'Checkout Test Book', 'Sam Lee', 19.99, 'USD'),
               ('9780000000040', 'Second Checkout Book', 'Maya Chen', 15.50, 'USD')
        ON CONFLICT DO NOTHING;
        UPDATE books SET price = 19.99 WHERE isbn = '9780000000033';
        DELETE FROM book_inventory;
        """)
class CheckoutControllerTest {

    private static final String ORDERS = "/api/v1/orders";
    private static final String CART = "/api/v1/cart";
    private static final String CHECKOUT = "/api/v1/checkout";
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private MockMvc mvc;
    private long bookId;
    private long secondBookId;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context, @Autowired FilterChainProxy securityFilters,
               @Autowired JdbcClient jdbcClient) {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilters).build();
        bookId = jdbcClient.sql("SELECT id FROM books WHERE isbn = '9780000000033'").query(Long.class).single();
        secondBookId = jdbcClient.sql("SELECT id FROM books WHERE isbn = '9780000000040'").query(Long.class).single();
    }

    @Test
    void checksOutTheCartAndKeepsOrderDetailsPrivate(@Autowired JdbcClient jdbcClient) throws Exception {
        var customer = CustomerSession.signIn(mvc);
        var otherCustomer = CustomerSession.signIn(mvc);
        addBook(customer, bookId);
        addBook(customer, secondBookId);
        var receipt = customer.write(checkout(UUID.randomUUID()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.createdAt").isString())
                .andReturn().getResponse();
        String location = receipt.getHeader(HttpHeaders.LOCATION);
        String orderId = JsonPath.read(receipt.getContentAsString(), "$.id");
        String createdAt = JsonPath.read(receipt.getContentAsString(), "$.createdAt");
        assertThat(location).isEqualTo(ORDERS + "/" + orderId);

        customer.perform(get(CART)).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        jdbcClient.sql("UPDATE books SET price = 29.99 WHERE id = :id").param("id", bookId).update();
        customer.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.createdAt").value(createdAt))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].bookId").value(bookId))
                .andExpect(jsonPath("$.items[0].unitPrice").value(19.99))
                .andExpect(jsonPath("$.items[1].bookId").value(secondBookId));

        otherCustomer.perform(get(location)).andExpect(status().isNotFound());
        mvc.perform(get(location)).andExpect(status().isUnauthorized());
        customer.perform(get(ORDERS + "/invalid-id")).andExpect(status().isBadRequest());
        otherCustomer.perform(get(ORDERS)).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        customer.perform(get(ORDERS).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(location.substring(ORDERS.length() + 1)))
                .andExpect(jsonPath("$.totalElements").value(1));
        customer.perform(get(ORDERS).param("size", "101")).andExpect(status().isBadRequest());
    }

    @Test
    void retriesTheSameCheckoutWithoutConsumingNewCartItems(@Autowired JdbcClient jdbc) throws Exception {
        var customer = CustomerSession.signIn(mvc);
        var key = UUID.randomUUID();
        addBook(customer, bookId);
        String firstOrder = placeOrder(customer, key);

        addBook(customer, bookId);
        assertThat(placeOrder(customer, key)).isEqualTo(firstOrder);
        customer.perform(get(CART)).andExpect(jsonPath("$.items[0].quantity").value(2));
        customer.perform(get(ORDERS)).andExpect(jsonPath("$.totalElements").value(1));
        var orderId = UUID.fromString(firstOrder.substring(ORDERS.length() + 1));
        assertThat(jdbc.sql("SELECT order_id FROM order_outbox WHERE order_id = :id")
                .param("id", orderId).query(UUID.class).list()).containsExactly(orderId);
    }

    @Test
    void concurrentRetriesCreateOnlyOneOrder() throws Exception {
        var customer = CustomerSession.signIn(mvc);
        var signedInAgain = CustomerSession.signIn(mvc, customer.email());
        addBook(customer, bookId);
        var key = UUID.randomUUID();
        var start = new CountDownLatch(1);
        try (var requests = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = requests.submit(() -> {
                start.await();
                return placeOrder(customer, key);
            });
            var second = requests.submit(() -> {
                start.await();
                return placeOrder(signedInAgain, key);
            });
            start.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(second.get(10, TimeUnit.SECONDS));
        }
        customer.perform(get(ORDERS)).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void checksAuthenticationCsrfAndAnEmptyCart() throws Exception {
        var customer = CustomerSession.signIn(mvc);
        mvc.perform(get(ORDERS)).andExpect(status().isUnauthorized());
        customer.perform(checkout(UUID.randomUUID())).andExpect(status().isForbidden());
        customer.write(post(CHECKOUT)).andExpect(status().isBadRequest());
        customer.write(post(CHECKOUT).header(IDEMPOTENCY_KEY, "invalid")).andExpect(status().isBadRequest());
        customer.write(checkout(UUID.randomUUID())).andExpect(status().isConflict());
        customer.write(post(ORDERS)).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void keepsTheCartIfSavingTheOrderFails(@Autowired JdbcClient jdbcClient) throws Exception {
        var customer = CustomerSession.signIn(mvc);
        jdbcClient.sql("""
                INSERT INTO books (isbn, title, author, price, currency)
                VALUES ('9780000000057', 'Rollback Test Book', 'Sam Lee', 19.99, 'USD')
                """).update();
        long rejectedBookId = jdbcClient.sql("SELECT id FROM books WHERE isbn = '9780000000057'")
                .query(Long.class).single();
        addBook(customer, rejectedBookId);
        jdbcClient.sql("ALTER TABLE order_items ADD CONSTRAINT test_reject_item CHECK (book_id <> %d)"
                .formatted(rejectedBookId)).update();
        try {
            assertThatThrownBy(() -> customer.write(checkout(UUID.randomUUID())))
                    .hasCauseInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbcClient.sql("ALTER TABLE order_items DROP CONSTRAINT test_reject_item").update();
        }

        customer.perform(get(CART)).andExpect(jsonPath("$.items[0].quantity").value(2));
        customer.perform(get(ORDERS)).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void paginatesOrderHistoryNewestFirst() throws Exception {
        var customer = CustomerSession.signIn(mvc);
        addBook(customer, bookId);
        String earlierOrder = placeOrder(customer, UUID.randomUUID());
        addBook(customer, secondBookId);
        String laterOrder = placeOrder(customer, UUID.randomUUID());

        customer.perform(get(ORDERS).param("size", "1"))
                .andExpect(jsonPath("$.items[0].id").value(laterOrder.substring(ORDERS.length() + 1)))
                .andExpect(jsonPath("$.totalPages").value(2));
        customer.perform(get(ORDERS).param("page", "1").param("size", "1"))
                .andExpect(jsonPath("$.items[0].id").value(earlierOrder.substring(ORDERS.length() + 1)));
    }

    private static void addBook(CustomerSession customer, long bookId) throws Exception {
        customer.write(put(CART + "/items/{bookId}", bookId).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity":2}
                                """))
                .andExpect(status().isNoContent());
    }

    @Test
    void processesCompetingOrdersAndIgnoresRedelivery(@Autowired JdbcClient jdbc,
                                                     @Autowired OrderProcessingService processor) throws Exception {
        jdbc.sql("INSERT INTO book_inventory VALUES (:id, 5)").param("id", bookId).update();
        var customer = CustomerSession.signIn(mvc);
        var orderIds = new ArrayList<UUID>();
        for (int i = 0; i < 20; i++) {
            customer.write(put(CART + "/items/{bookId}", bookId).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"quantity\":1}")).andExpect(status().isNoContent());
            String location = placeOrder(customer, UUID.randomUUID());
            orderIds.add(UUID.fromString(location.substring(ORDERS.length() + 1)));
        }
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var attempts = orderIds.stream().map(id -> executor.submit(() -> processor.process(id))).toList();
            for (var attempt : attempts) {
                attempt.get(10, TimeUnit.SECONDS);
            }
        }
        for (var id : orderIds) {
            processor.process(id);
        }
        var outcomes = jdbc.sql("SELECT status FROM customer_orders WHERE id IN (:ids)")
                .param("ids", orderIds).query(String.class).list();
        assertThat(outcomes).containsOnly("CONFIRMED", "REJECTED");
        assertThat(outcomes.stream().filter("CONFIRMED"::equals).count()).isEqualTo(5);
        assertThat(outcomes.stream().filter("REJECTED"::equals).count()).isEqualTo(15);
        assertThat(jdbc.sql("SELECT available_quantity FROM book_inventory WHERE book_id = :id")
                .param("id", bookId).query(Integer.class).single()).isZero();
    }

    @Test
    void rejectsAnIncompleteOrderWithoutDeductingOtherItems(@Autowired JdbcClient jdbc,
                                                            @Autowired OrderProcessingService processor) throws Exception {
        jdbc.sql("INSERT INTO book_inventory VALUES (:id, 5)").param("id", bookId).update();
        var customer = CustomerSession.signIn(mvc);
        addBook(customer, bookId);
        addBook(customer, secondBookId);
        String location = placeOrder(customer, UUID.randomUUID());
        processor.process(UUID.fromString(location.substring(ORDERS.length() + 1)));
        customer.perform(get(location)).andExpect(jsonPath("$.status").value("REJECTED"));
        assertThat(jdbc.sql("SELECT available_quantity FROM book_inventory WHERE book_id = :id")
                .param("id", bookId).query(Integer.class).single()).isEqualTo(5);
    }

    private static String placeOrder(CustomerSession customer, UUID key) throws Exception {
        var response = customer.write(checkout(key))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn()
                .getResponse();
        String location = response.getHeader(HttpHeaders.LOCATION);
        assertThat(location).startsWith(ORDERS + "/");
        return location;
    }

    private static MockHttpServletRequestBuilder checkout(UUID key) {
        return post(CHECKOUT).header(IDEMPOTENCY_KEY, key);
    }
}
