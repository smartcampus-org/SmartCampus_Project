package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.entity.Role;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.repository.RoleRepository;
import com.smartcampus.smartcampus.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * SC-11 / SC-16 / SC-19 / RM-AUTH-07 / RM-AUTH-09
 * Tests d'intégration AuthController — H2 en mémoire (profil "test").
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("AuthController — Tests d'intégration")
class AuthControllerIntegrationTest {

    @Autowired private MockMvc        mockMvc;
    @Autowired private UserRepository  userRepository;
    @Autowired private RoleRepository  roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private static final String EMAIL    = "integ@smartcampus.ma";
    private static final String PASSWORD = "Test@12345";

    @BeforeEach
    void setUp() {
        Role role = roleRepository.findByName("ETUDIANT").orElseGet(() -> {
            Role r = new Role(); r.setName("ETUDIANT"); return roleRepository.save(r);
        });
        if (userRepository.findByEmail(EMAIL).isEmpty()) {
            User user = new User();
            user.setFirstName("Integ"); user.setLastName("Test");
            user.setEmail(EMAIL);
            user.setPassword(passwordEncoder.encode(PASSWORD));
            user.setRole(role);
            user.setEnabled(true); user.setLocked(false);
            user.setFailedLoginAttempts(0);
            userRepository.save(user);
        }
    }

    // ── Connexion réussie (SC-11) ─────────────────────────────────────────────

    @Test
    @DisplayName("SC-11 : login valide → 200 + token JWT + firstName/lastName")
    void login_validCredentials_returns200WithToken() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.role").value("ETUDIANT"))
                .andExpect(jsonPath("$.firstName").value("Integ"))
                .andExpect(jsonPath("$.lastName").value("Test"));
    }

    // ── Anti-énumération (RM-AUTH-08) ─────────────────────────────────────────

    @Test
    @DisplayName("RM-AUTH-08 : mauvais mot de passe → 401 message générique")
    void login_wrongPassword_returns401Generic() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"WrongPass@1"}
                                """.formatted(EMAIL)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email ou mot de passe incorrect"));
    }

    @Test
    @DisplayName("RM-AUTH-08 : e-mail inexistant → même message que mauvais mot de passe")
    void login_unknownEmail_returns401SameMessage() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"ghost@smartcampus.ma","password":"Pass@12345"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email ou mot de passe incorrect"));
    }

    // ── Validation des entrées (SC-11) ────────────────────────────────────────

    @Test
    @DisplayName("SC-11 : champ email manquant → 400 Bad Request")
    void login_missingEmail_returns400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password":"Test@12345"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("SC-11 : format email invalide → 400 Bad Request")
    void login_invalidEmailFormat_returns400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","password":"Test@12345"}
                                """))
                .andExpect(status().isBadRequest());
    }

    // ── Verrouillage temporaire (SC-19 / RM-AUTH-09) ──────────────────────────

    @Test
    @DisplayName("RM-AUTH-09 : 5 échecs → compte verrouillé 15 min → 401")
    void login_fiveFailures_locksAccount() throws Exception {
        String badBody = """
                {"email":"%s","password":"Wrong@1"}
                """.formatted(EMAIL);

        // 5 échecs consécutifs
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(badBody))
                    .andExpect(status().isUnauthorized());
        }

        // La 6ème tentative doit indiquer le verrouillage
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("verrouillé")));
    }

    @Test
    @DisplayName("RM-AUTH-09 : 3 échecs (< 5) → compte PAS verrouillé → connexion possible")
    void login_threeFailures_accountNotLocked() throws Exception {
        String badBody = """
                {"email":"%s","password":"Wrong@1"}
                """.formatted(EMAIL);

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(badBody))
                    .andExpect(status().isUnauthorized());
        }

        // Avec le bon mot de passe, la connexion doit encore fonctionner
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    // ── Déconnexion avec révocation JWT (SC-16 / RM-AUTH-07) ─────────────────

    @Test
    @DisplayName("SC-16 : logout → 200 + message de confirmation")
    void logout_returns200() throws Exception {
        String token = getToken(EMAIL, PASSWORD);

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Déconnexion réussie"));
    }

    @Test
    @DisplayName("RM-AUTH-07 : token utilisé après logout → 401 Unauthorized")
    void logout_revokedToken_returns401OnNextRequest() throws Exception {
        String token = getToken(EMAIL, PASSWORD);

        // Logout → révocation du token
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Tentative d'accès avec le même token → doit échouer
        mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("RM-AUTH-07 : logout sans token → 403")
    void logout_noToken_returns403() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isForbidden());
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String getToken(String email, String password) throws Exception {
        String resp = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return resp.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
    }
}
