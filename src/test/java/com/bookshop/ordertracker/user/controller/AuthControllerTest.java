package com.bookshop.ordertracker.user.controller;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class AuthControllerTest {

    private static final String AUTH = "/api/v1/auth";
    private static final String PASSWORD = "a long test passphrase";

    private MockMvc mvc;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context, @Autowired FilterChainProxy securityFilterChain) {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    @Test
    void registersSignsInAndSignsOut(@Autowired JdbcClient jdbcClient) throws Exception {
        String email = newEmail();
        var registration = sendWithCsrf(registration(email.toUpperCase(Locale.ROOT), PASSWORD), null)
                .andExpect(status().isNoContent())
                .andReturn();
        var session = (MockHttpSession) registration.getRequest().getSession(false);
        String anonymousSessionId = session.getId();

        String hash = jdbcClient.sql("SELECT password_hash FROM user_accounts WHERE email = :email")
                .param("email", email)
                .query(String.class)
                .single();
        assertThat(hash).startsWith("$argon2id$").isNotEqualTo(PASSWORD);

        sendWithCsrf(login(email, "wrong password"), session).andExpect(status().isUnauthorized());
        mvc.perform(get(AUTH + "/me").session(session)).andExpect(status().isUnauthorized());

        var login = sendWithCsrf(login(email, PASSWORD), session)
                .andExpect(status().isNoContent())
                .andReturn();
        var authenticatedSession = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(authenticatedSession.getId()).isNotEqualTo(anonymousSessionId);

        mvc.perform(get(AUTH + "/me").session(authenticatedSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        mvc.perform(post(AUTH + "/logout").session(authenticatedSession)).andExpect(status().isForbidden());
        sendWithCsrf(post(AUTH + "/logout"), authenticatedSession).andExpect(status().isNoContent());
        assertThat(authenticatedSession.isInvalid()).isTrue();
        mvc.perform(get(AUTH + "/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateSignupDoesNotReplaceTheExistingPassword() throws Exception {
        String email = newEmail();
        sendWithCsrf(registration(email, PASSWORD), null).andExpect(status().isNoContent());
        sendWithCsrf(registration(email, "a different passphrase"), null).andExpect(status().isNoContent());
        sendWithCsrf(login(email, "a different passphrase"), null).andExpect(status().isUnauthorized());
        sendWithCsrf(login(email, PASSWORD), null).andExpect(status().isNoContent());
    }

    @Test
    void rejectsInvalidSignupAndRequestsWithoutCsrf() throws Exception {
        sendWithCsrf(registration("not-an-email", PASSWORD), null).andExpect(status().isBadRequest());
        sendWithCsrf(registration(newEmail(), "short"), null).andExpect(status().isBadRequest());
        mvc.perform(registration(newEmail(), PASSWORD)).andExpect(status().isForbidden());
        mvc.perform(login(newEmail(), PASSWORD)).andExpect(status().isForbidden());
    }

    @Test
    void keepsTheBookCatalogPublic() throws Exception {
        mvc.perform(get("/api/v1/books")).andExpect(status().isOk());
    }

    @Test
    void keepsTheExistingOrderApiAvailable() throws Exception {
        var response = mvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":"BOOK-002","quantity":1}
                                """))
                .andExpect(status().isAccepted())
                .andReturn()
                .getResponse();
        mvc.perform(get(response.getHeader("Location"))).andExpect(status().isOk());
    }

    private ResultActions sendWithCsrf(MockHttpServletRequestBuilder request, MockHttpSession session) throws Exception {
        var tokenRequest = get(AUTH + "/csrf");
        if (session != null) {
            tokenRequest.session(session);
        }
        var tokenResponse = mvc.perform(tokenRequest).andExpect(status().isOk()).andReturn();
        String json = tokenResponse.getResponse().getContentAsString();
        String headerName = JsonPath.read(json, "$.headerName");
        String token = JsonPath.read(json, "$.token");
        var csrfSession = (MockHttpSession) tokenResponse.getRequest().getSession(false);
        return mvc.perform(request.session(csrfSession)
                .header(headerName, token)
                .with(servletRequest -> {
                    servletRequest.setRequestedSessionId(csrfSession.getId());
                    servletRequest.setRequestedSessionIdValid(true);
                    return servletRequest;
                }));
    }

    private static MockHttpServletRequestBuilder registration(String email, String password) {
        return post(AUTH + "/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, password));
    }

    private static MockHttpServletRequestBuilder login(String email, String password) {
        return post(AUTH + "/login").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", email)
                .param("password", password);
    }

    private static String newEmail() {
        return UUID.randomUUID() + "@example.test";
    }
}
