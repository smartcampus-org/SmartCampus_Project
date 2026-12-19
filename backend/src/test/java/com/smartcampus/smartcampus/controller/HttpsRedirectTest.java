package com.smartcampus.smartcampus.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Sprint 5 — RM-SEC-07 — Avec {@code app.security.require-https=true} (profil prod) :
 * HTTP est redirigé vers HTTPS et HSTS est envoyé sur HTTPS.
 */
@SpringBootTest(properties = "app.security.require-https=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("RM-SEC-07 — HTTPS obligatoire en production")
class HttpsRedirectTest {

    @Autowired private MockMvc mockMvc;

    @Test
    @DisplayName("Une requête HTTP est redirigée vers HTTPS")
    void httpRedirected() throws Exception {
        mockMvc.perform(get("/api/auth/email-domains"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("https://")));
    }

    @Test
    @DisplayName("Une requête HTTPS passe et reçoit l'en-tête HSTS (1 an)")
    void httpsServedWithHsts() throws Exception {
        mockMvc.perform(get("https://localhost/api/auth/email-domains"))
                .andExpect(status().isOk())
                .andExpect(header().string("Strict-Transport-Security", containsString("max-age=31536000")));
    }
}
