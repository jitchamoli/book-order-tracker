package com.bookshop.ordertracker;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.DispatcherServlet;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class BookOrderTrackerApplicationTest {

    @Test
    void startsWebApplication(@Autowired DispatcherServlet dispatcherServlet) {
        assertThat(dispatcherServlet).isNotNull();
    }
}
