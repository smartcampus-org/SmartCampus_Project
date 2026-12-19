package com.smartcampus.smartcampus;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Sprint 5 — RM-AUTH-07 — Déconnexion avec la liste des JWT révoqués dans un vrai Redis
 * (Testcontainers). Ignoré automatiquement sans Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "app.token-blacklist.store=redis")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Redis — JWT révoqués partagés (Testcontainers)")
class RedisTokenBlacklistTest {

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);

    @Autowired private MockMvc             mockMvc;
    @Autowired private StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("Après la déconnexion, le token est refusé et seule son empreinte est dans Redis, avec un TTL")
    void logoutRevokesInRedis() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"etudiant@smartcampus.ma\",\"password\":\"Etudiant@12345\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = body.replaceAll("(?s).*\"accessToken\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/user/profile").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/user/profile").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        Set<String> keys = redisTemplate.keys("smartcampus:revoked-jwt:*");
        assertThat(keys).isNotEmpty().allMatch(k -> !k.contains(token) && k.length() == 24 + 64);
        assertThat(redisTemplate.getExpire(keys.iterator().next())).isPositive();
    }
}
