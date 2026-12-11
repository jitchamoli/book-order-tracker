package com.example.bookordertracker;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.servlet.DispatcherServlet;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class BookOrderTrackerApplicationTest {

    @Test
    void startsWebApplication(@Autowired DispatcherServlet dispatcherServlet) {
        assertThat(dispatcherServlet).isNotNull();
    }
}
