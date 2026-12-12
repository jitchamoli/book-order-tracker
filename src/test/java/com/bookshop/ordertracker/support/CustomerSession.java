package com.bookshop.ordertracker.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public record CustomerSession(MockMvc mvc, MockHttpSession session, String email) {

    private static final String PASSWORD = "a long test passphrase";

    public static CustomerSession signIn(MockMvc mvc) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        var csrf = csrf(mvc, null);
        mvc.perform(csrf.apply(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD))))
                .andExpect(status().isNoContent());
        return login(mvc, email, csrf);
    }

    public static CustomerSession signIn(MockMvc mvc, String email) throws Exception {
        return login(mvc, email, csrf(mvc, null));
    }

    private static CustomerSession login(MockMvc mvc, String email, Csrf csrf) throws Exception {
        var login = mvc.perform(csrf.apply(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("email", email)
                        .param("password", PASSWORD)))
                .andExpect(status().isNoContent())
                .andReturn();
        return new CustomerSession(mvc, (MockHttpSession) login.getRequest().getSession(false), email);
    }

    public ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.session(session));
    }

    public ResultActions write(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(csrf(mvc, session).apply(request));
    }

    private static Csrf csrf(MockMvc mvc, MockHttpSession session) throws Exception {
        var request = get("/api/v1/auth/csrf");
        if (session != null) {
            request.session(session);
        }
        var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        String body = result.getResponse().getContentAsString();
        return new Csrf((MockHttpSession) result.getRequest().getSession(false),
                JsonPath.read(body, "$.headerName"), JsonPath.read(body, "$.token"));
    }

    private record Csrf(MockHttpSession session, String headerName, String token) {
        MockHttpServletRequestBuilder apply(MockHttpServletRequestBuilder request) {
            return request.session(session).header(headerName, token);
        }
    }
}
