package com.bookshop.ordertracker.book.controller;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql(statements = """
        INSERT INTO books (isbn, title, author, price, currency) VALUES
            ('9780000000002', 'Kafka Basics', 'Alex Chen', 24.50, 'USD'),
            ('9780000000000', 'Java Basics', 'Sam Lee', 19.99, 'USD'),
            ('9780000000001', 'Java Basics', 'Jo Patel', 22.00, 'USD');
        """)
class BookControllerTest {

    private static final String BOOKS = "/api/v1/books";

    private MockMvc mvc;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context, @Autowired FilterChainProxy securityFilters) {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilters).build();
    }

    @Test
    void returnsPublicBookDetails(@Autowired JdbcClient jdbcClient) throws Exception {
        long bookId = jdbcClient.sql("SELECT id FROM books WHERE isbn = :isbn")
                .param("isbn", "9780000000002")
                .query(Long.class)
                .single();
        mvc.perform(get(BOOKS + "/{id}", bookId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookId))
                .andExpect(jsonPath("$.isbn").value("9780000000002"))
                .andExpect(jsonPath("$.title").value("Kafka Basics"))
                .andExpect(jsonPath("$.author").value("Alex Chen"))
                .andExpect(jsonPath("$.price").value(24.50))
                .andExpect(jsonPath("$.currency").value("USD"));
    }

    @Test
    void returnsNotFoundForAnUnknownBook() throws Exception {
        mvc.perform(get(BOOKS + "/{id}", Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "not-an-id"})
    void rejectsInvalidBookIds(String id) throws Exception {
        mvc.perform(get(BOOKS + "/{id}", id)).andExpect(status().isBadRequest());
    }

    @Test
    void returnsBooksAndPaginationMetadata() throws Exception {
        mvc.perform(get(BOOKS).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].isbn").value("9780000000000"))
                .andExpect(jsonPath("$.items[0].price").value(19.99))
                .andExpect(jsonPath("$.items[0].currency").value("USD"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3));

        mvc.perform(get(BOOKS).param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].isbn").value("9780000000001"));
    }

    @Test
    void defaultsToTheFirstPageOfTwentyBooks() throws Exception {
        mvc.perform(get(BOOKS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void returnsAnEmptyPagePastTheEndOfTheCatalog() throws Exception {
        mvc.perform(get(BOOKS).param("page", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void followsCatalogCursorsAcrossDuplicateTitlesEvenAfterTheAnchorIsDeleted(@Autowired JdbcClient jdbc)
            throws Exception {
        var first = mvc.perform(get(BOOKS).param("cursor", "").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].isbn").value("9780000000000"))
                .andExpect(jsonPath("$.totalElements").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.nextCursor").isString())
                .andReturn().getResponse();
        String cursor = JsonPath.read(first.getContentAsString(), "$.nextCursor");

        jdbc.sql("DELETE FROM books WHERE isbn = '9780000000000'").update();

        mvc.perform(get(BOOKS).param("cursor", cursor).param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].isbn").value("9780000000001"))
                .andExpect(jsonPath("$.items[1].isbn").value("9780000000002"))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }

    @Test
    void rejectsMalformedCursorsAndMixedPaginationModes() throws Exception {
        mvc.perform(get(BOOKS).param("cursor", "invalid!")).andExpect(status().isBadRequest());
        mvc.perform(get(BOOKS).param("cursor", "").param("page", "0")).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "page=invalid", "size=0", "size=101"})
    void rejectsInvalidPagination(String input) throws Exception {
        String[] parameter = input.split("=", 2);
        mvc.perform(get(BOOKS).param(parameter[0], parameter[1]))
                .andExpect(status().isBadRequest());
    }
}
