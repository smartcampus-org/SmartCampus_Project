package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.entity.Role;
import com.smartcampus.smartcampus.repository.RoleRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * SC-15 / SC-16 / SC-19 / SC-88 / SC-90 — Tests d'intégration UserController.
 * <p>
 * RM-AUTH-01 : rôle attribué automatiquement selon le domaine email.
 * Pas de champ "role" dans le payload d'inscription.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("UserController — Tests d'intégration")
class UserControllerIntegrationTest {

    @Autowired private MockMvc        mockMvc;
    @Autowired private RoleRepository roleRepository;

    @BeforeEach
    void setUp() {
        ensureRole("ETUDIANT");
        ensureRole("PROFESSEUR");
        ensureRole("PERSONNEL");
        ensureRole("ADMIN");
    }

    private void ensureRole(String name) {
        roleRepository.findByName(name).orElseGet(() -> {
            Role r = new Role(); r.setName(name); return roleRepository.save(r);
        });
    }

    // ── Inscription (SC-15 / RM-AUTH-01) ─────────────────────────────────────

    @Test
    @DisplayName("RM-AUTH-01 : @etu.univ.fr → rôle ETUDIANT attribué automatiquement")
    void register_etuDomain_assignsEtudiantRole() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Alice","lastName":"Martin",
                                 "email":"alice@etu.univ.fr","password":"Secure@123"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ETUDIANT"));
    }

    @Test
    @DisplayName("RM-AUTH-01 : prof.xxx@univ.fr → rôle PROFESSEUR attribué automatiquement")
    void register_profPrefix_assignsProfesseurRole() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Bob","lastName":"Dupont",
                                 "email":"prof.dupont@univ.fr","password":"Secure@123"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PROFESSEUR"));
    }

    @Test
    @DisplayName("RM-AUTH-01 : personnel.xxx@univ.fr → rôle PERSONNEL attribué automatiquement")
    void register_personnelPrefix_assignsPersonnelRole() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Claire","lastName":"Blanc",
                                 "email":"personnel.blanc@univ.fr","password":"Secure@123"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PERSONNEL"));
    }

    @Test
    @DisplayName("RM-AUTH-01 : @admin.univ.fr → rôle ADMIN attribué automatiquement")
    void register_adminDomain_assignsAdminRole() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Root","lastName":"Admin",
                                 "email":"root@admin.univ.fr","password":"Secure@123"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    @DisplayName("RM-AUTH-02 : domaine inconnu → 400 Bad Request")
    void register_unknownDomain_returns400() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Test","lastName":"User",
                                 "email":"test@gmail.com","password":"Secure@123"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("RM-AUTH-04 : mot de passe sans caractère spécial → 400")
    void register_passwordNoSpecialChar_returns400() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Test","lastName":"User",
                                 "email":"test2@etu.univ.fr","password":"Password1"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.password").exists());
    }

    @Test
    @DisplayName("RM-AUTH-03 : e-mail déjà utilisé → 409 Conflict")
    void register_duplicateEmail_returns409() throws Exception {
        String body = """
                {"firstName":"A","lastName":"B",
                 "email":"dup@etu.univ.fr","password":"Secure@123"}
                """;
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    // ── Profil (SC-20) ────────────────────────────────────────────────────────

    @Test
    @DisplayName("SC-20 : profil sans token → 401/403")
    void profile_noToken_returns4xx() throws Exception {
        mockMvc.perform(get("/api/user/profile"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("SC-20 : profil avec token valide → 200 + email retourné")
    void profile_withValidToken_returns200() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"firstName":"Profil","lastName":"Test",
                         "email":"profil@etu.univ.fr","password":"Secure@123"}
                        """));

        String resp = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"profil@etu.univ.fr","password":"Secure@123"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String token = resp.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("profil@etu.univ.fr"));
    }

    // ── Réinitialisation (SC-17 / SC-101) ────────────────────────────────────

    @Test
    @DisplayName("SC-101 : forgot-password sur email inconnu → 200 message générique")
    void forgotPassword_unknownEmail_returns200Generic() throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"ghost@etu.univ.fr"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").exists());
    }

    // ── Accès selon le rôle (SC-18) ───────────────────────────────────────────

    @Test
    @DisplayName("SC-18 : route admin sans token → 403")
    void adminRoute_noToken_returns4xx() throws Exception {
        mockMvc.perform(get("/api/admin/test"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("SC-18 : route admin avec token ETUDIANT → 403")
    void adminRoute_etudiantToken_returns403() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"firstName":"Stud","lastName":"Role",
                         "email":"studrole@etu.univ.fr","password":"Secure@123"}
                        """));

        String resp = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"studrole@etu.univ.fr","password":"Secure@123"}
                                """))
                .andReturn().getResponse().getContentAsString();

        String token = resp.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/admin/test")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    // ── Verrouillage temporaire (SC-19 / RM-AUTH-09) ─────────────────────────

    @Test
    @DisplayName("SC-19 : 5 échecs consécutifs → compte verrouillé → 401 avec message verrouillé")
    void login_fiveFailures_locksAccount() throws Exception {
        // Créer le compte
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"firstName":"Lock","lastName":"Test",
                         "email":"locktest@etu.univ.fr","password":"Secure@123"}
                        """));

        // 5 tentatives avec mauvais mot de passe
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"locktest@etu.univ.fr","password":"WrongPass@1"}
                                    """))
                    .andExpect(status().isUnauthorized());
        }

        // La 6ème tentative doit indiquer le verrouillage
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"locktest@etu.univ.fr","password":"WrongPass@1"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("verrouillé")));
    }
}
