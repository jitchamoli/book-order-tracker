package com.bookshop.ordertracker.order.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class OrderControllerTest {

    private static final String ORDERS = "/api/v1/orders";

    private MockMvc mvc;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void acceptsAnOrderThatCanBeRetrieved() throws Exception {
        var response = mvc.perform(post(ORDERS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":"BOOK-002","quantity":2}
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn()
                .getResponse();

        String location = response.getHeader(HttpHeaders.LOCATION);
        assertThat(location).startsWith(ORDERS + "/");
        String id = location.substring(ORDERS.length() + 1);

        mvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.productId").value("BOOK-002"))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"quantity\":1}",
            "{\"productId\":\" \",\"quantity\":1}",
            "{\"productId\":\"BOOK-002\"}",
            "{\"productId\":\"BOOK-002\",\"quantity\":0}",
            "{\"productId\":\"BOOK-002\",\"quantity\":-1}",
            "{\"productId\":\"BOOK-002\",\"quantity\":1.5}"
    })
    void rejectsInvalidOrders(String body) throws Exception {
        mvc.perform(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsNotFoundForAnUnknownOrder() throws Exception {
        mvc.perform(get(ORDERS + "/1d2be9ca-31c9-4f23-b46a-5b7af80ae2b9"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsAMalformedOrderId() throws Exception {
        mvc.perform(get(ORDERS + "/invalid"))
                .andExpect(status().isBadRequest());
    }
}
