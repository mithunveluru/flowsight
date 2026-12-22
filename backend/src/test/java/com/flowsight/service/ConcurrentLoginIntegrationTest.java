package com.flowsight.service;

import com.flowsight.dto.auth.LoginRequest;
import com.flowsight.dto.auth.RegisterRequest;
import com.flowsight.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

// The rate limiter and the audit log write on a second connection. A sign-in that keeps its own open
// meanwhile lets a burst as large as the pool block itself, and every other request with it.
@SpringBootTest(properties = {
    "spring.datasource.hikari.maximum-pool-size=4", "spring.datasource.hikari.connection-timeout=5000"})
@ActiveProfiles("test")
class ConcurrentLoginIntegrationTest {

    private static final int    PEOPLE   = 12;
    private static final String PASSWORD = "Sign-in-1234";

    @Autowired private AuthService    auth;
    @Autowired private UserRepository users;
    @Autowired private JdbcTemplate   jdbc;

    private final String run = UUID.randomUUID().toString();

    @AfterEach
    void tearDown() {
        for (int i = 0; i < PEOPLE; i++) users.findByEmail(email(i)).ifPresent(users::delete);
        jdbc.update("DELETE FROM rate_limit_windows");
    }

    @Test
    void aBurstLargerThanThePoolSignsEverybodyUpAndIn() throws Exception {
        atOnce(i -> {
            RegisterRequest request = new RegisterRequest();
            request.setEmail(email(i));
            request.setPassword(PASSWORD);
            request.setFullName("Burst " + i);
            return auth.register(request);
        });
        jdbc.update("DELETE FROM rate_limit_windows"); // the 20 a minute per address limit is not the subject
        atOnce(i -> {
            LoginRequest request = new LoginRequest();
            request.setEmail(email(i));
            request.setPassword(PASSWORD);
            return auth.login(request);
        });
    }

    private interface Call {
        Object run(int i);
    }

    private void atOnce(Call call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(PEOPLE);
        try {
            List<Callable<Object>> calls = new ArrayList<>();
            for (int i = 0; i < PEOPLE; i++) {
                int person = i;
                calls.add(() -> call.run(person));
            }
            for (Future<Object> f : pool.invokeAll(calls)) assertThat(f.get()).isNotNull();
        } finally {
            pool.shutdownNow();
        }
    }

    private String email(int i) {
        return "burst-" + i + "-" + run + "@example.com";
    }
}
