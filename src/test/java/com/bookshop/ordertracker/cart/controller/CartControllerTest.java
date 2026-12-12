package com.bookshop.ordertracker.cart.controller;

import com.bookshop.ordertracker.support.CustomerSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:cart;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@Sql(statements = """
        INSERT INTO books (isbn, title, author, price, currency)
        VALUES ('9780000000026', 'Test Book', 'Sam Lee', 19.99, 'USD')
        ON CONFLICT DO NOTHING;
        """)
class CartControllerTest {

    private static final String CART = "/api/v1/cart";
    private static final String CART_ITEM = CART + "/items/{bookId}";

    private MockMvc mvc;
    private long bookId;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context, @Autowired FilterChainProxy securityFilters,
               @Autowired JdbcClient jdbcClient) {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilters).build();
        bookId = jdbcClient.sql("SELECT id FROM books WHERE isbn = '9780000000026'").query(Long.class).single();
    }

    @Test
    void addsReplacesAndRemovesTheCustomersOwnItems() throws Exception {
        var first = CustomerSession.signIn(mvc);
        var second = CustomerSession.signIn(mvc);
        first.perform(get(CART)).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());

        first.write(quantity(bookId, "2")).andExpect(status().isNoContent());
        first.write(quantity(bookId, "3")).andExpect(status().isNoContent());
        first.perform(get(CART))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].bookId").value(bookId))
                .andExpect(jsonPath("$.items[0].title").value("Test Book"))
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.items[0].unitPrice").value(19.99));

        second.perform(get(CART)).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        second.write(quantity(bookId, "1")).andExpect(status().isNoContent());
        first.write(delete(CART_ITEM, bookId)).andExpect(status().isNoContent());
        first.write(delete(CART_ITEM, bookId)).andExpect(status().isNoContent());
        first.perform(get(CART)).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        second.perform(get(CART)).andExpect(jsonPath("$.items[0].quantity").value(1));
    }

    @Test
    void requiresSignInAndCsrf() throws Exception {
        mvc.perform(get(CART)).andExpect(status().isUnauthorized());
        var shopper = CustomerSession.signIn(mvc);
        shopper.perform(quantity(bookId, "1")).andExpect(status().isForbidden());
        shopper.perform(delete(CART_ITEM, bookId)).andExpect(status().isForbidden());
    }

    @Test
    void rejectsAnUnknownBook() throws Exception {
        CustomerSession.signIn(mvc).write(quantity(Long.MAX_VALUE, "1")).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "100", "1.5", "null"})
    void rejectsInvalidQuantities(String value) throws Exception {
        CustomerSession.signIn(mvc).write(quantity(bookId, value)).andExpect(status().isBadRequest());
    }

    private static MockHttpServletRequestBuilder quantity(long bookId, String quantity) {
        return put(CART_ITEM, bookId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantity\":" + quantity + "}");
    }
}
