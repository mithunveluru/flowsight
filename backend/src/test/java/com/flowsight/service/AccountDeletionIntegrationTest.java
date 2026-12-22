package com.flowsight.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.flowsight.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Through the real filter chain: nothing that belongs to a deleted account may survive, and nobody else's may go.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountDeletionIntegrationTest {

    private static final String PASSWORD = "Delete-me-1234";

    @Autowired private MockMvc        mvc;
    @Autowired private ObjectMapper   json;
    @Autowired private JdbcTemplate   jdbc;
    @Autowired private UserRepository users;

    private String email;
    private String token;
    private UUID   id;
    private UUID   otherId;

    @BeforeEach
    void setUp() throws Exception {
        email = "delete-" + UUID.randomUUID() + "@example.com";
        ObjectNode me = register(email);
        token = me.get("token").asText();
        id = UUID.fromString(me.at("/user/id").asText());
        otherId = UUID.fromString(register("other-" + UUID.randomUUID() + "@example.com").at("/user/id").asText());
    }

    @AfterEach
    void tearDown() {
        users.deleteAllById(List.of(id, otherId));
        jdbc.update("DELETE FROM rate_limit_windows");
    }

    @Test
    void deletesEveryRowAndFileOfTheAccountAndNobodyElses() throws Exception {
        Path pdf = Files.createTempFile("flowsight-report", ".pdf");
        jdbc.update("INSERT INTO report_jobs (user_id, period_start, period_end, period_label, status, pdf_path) "
            + "VALUES (?, now()::date, now()::date, 'x', 'READY', ?)", id, pdf.toString());
        login(email, "Wrong-pass-1", "203.0.113.7").andExpect(status().isUnauthorized()); // audit row with only the email

        delete(PASSWORD).andExpect(status().isNoContent());

        List<String> tables = jdbc.queryForList(
            "SELECT table_name FROM information_schema.columns WHERE table_schema = 'public' AND column_name = 'user_id'",
            String.class);
        assertThat(tables).hasSizeGreaterThan(8);
        for (String table : tables) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE user_id = ?", Integer.class, id))
                .as(table).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE metadata::text LIKE ?", Integer.class,
            "%" + email + "%")).isZero();
        assertThat(pdf).doesNotExist();
        assertThat(users.existsById(id)).isFalse();
        assertThat(users.existsById(otherId)).isTrue();
        mvc.perform(get("/api/v1/account").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordDeletesNothingAndGuessingIsLimited() throws Exception {
        for (int i = 0; i < 5; i++) delete("Wrong-pass-1").andExpect(status().isBadRequest());
        delete(PASSWORD).andExpect(status().isTooManyRequests());
        assertThat(users.existsById(id)).isTrue();
    }

    @Test
    void guessingOneAccountIsLimitedAcrossAddresses() throws Exception {
        for (int i = 0; i < 10; i++) login(email, "Wrong-pass-1", "203.0.113." + i).andExpect(status().isUnauthorized());
        login(email, PASSWORD, "203.0.113.99").andExpect(status().isTooManyRequests());
    }

    @Test
    void auditKeepsTheAddressTheProxySawNotTheOneTheClientClaimed() throws Exception {
        login(email, PASSWORD, "1.2.3.4, 203.0.113.50").andExpect(status().isOk());
        assertThat(jdbc.queryForList("SELECT ip_address FROM audit_logs WHERE user_id = ? AND action = 'USER_LOGIN'",
            String.class, id)).containsExactly("203.0.113.50");
    }

    @Test
    void passwordBeyondTheBcryptLimitIsAValidationError() throws Exception {
        for (String tooLong : List.of("Aa1" + "x".repeat(80), "Aa1" + "é".repeat(60))) {
            mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("fullName", "Long Password",
                    "email", "long-" + UUID.randomUUID() + "@example.com", "password", tooLong))))
                .andExpect(status().isBadRequest());
        }
    }

    private ResultActions delete(String password) throws Exception {
        return mvc.perform(post("/api/v1/account/delete").header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("password", password))));
    }

    private ResultActions login(String who, String password, String forwardedFor) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").header("X-Forwarded-For", forwardedFor)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("email", who, "password", password))));
    }

    private ObjectNode register(String who) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("fullName", "Test User", "email", who, "password", PASSWORD))))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return (ObjectNode) json.readTree(body);
    }
}
