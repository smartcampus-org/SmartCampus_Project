package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.entity.Role;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.repository.RoleRepository;
import com.smartcampus.smartcampus.repository.UserRepository;
import com.smartcampus.smartcampus.service.EmailService;
import com.smartcampus.smartcampus.service.JwtService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * RM-AUTH-01/02/03 — Création des comptes par l'Administrateur (plus d'inscription publique),
 * profil (SC-20), réinitialisation (SC-17 / SC-101), accès par rôle (SC-18) et verrouillage (SC-19).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("UserController / création des comptes — Tests d'intégration")
class UserControllerIntegrationTest {

    private static final String PASSWORD = "Secure@123";

    @Autowired private MockMvc         mockMvc;
    @Autowired private RoleRepository  roleRepository;
    @Autowired private UserRepository  userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService      jwtService;
    @MockitoSpyBean private EmailService emailService;

    private String adminToken;

    @BeforeEach
    void setUp() {
        ensureRole("ETUDIANT");
        ensureRole("PROFESSEUR");
        ensureRole("PERSONNEL");
        ensureRole("ADMIN");
        adminToken = jwtService.generateToken(user("uc.root@admin.univ.fr", "ADMIN"));
    }

    private Role ensureRole(String name) {
        return roleRepository.findByName(name).orElseGet(() -> {
            Role r = new Role(); r.setName(name); return roleRepository.save(r);
        });
    }

    private User user(String email, String roleName) {
        User u = new User();
        u.setFirstName("Test");
        u.setLastName(roleName);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode(PASSWORD));
        u.setRole(ensureRole(roleName));
        u.setEnabled(true);
        return userRepository.save(u);
    }

    private String token(String email) throws Exception {
        String resp = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return resp.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
    }

    private String create(String email, String role) {
        String roleJson = role == null ? "" : ",\"role\":\"" + role + "\"";
        return "{\"firstName\":\"Alice\",\"lastName\":\"Martin\",\"email\":\"%s\"%s}".formatted(email, roleJson);
    }

    // ── RM-AUTH-03 — Plus d'inscription publique ─────────────────────────────

    @Test
    @DisplayName("RM-AUTH-03 : l'inscription publique est fermée (POST /api/auth/register → 403)")
    void publicRegister_isClosed() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Alice","lastName":"Martin",
                                 "email":"alice@etu.univ.fr","password":"Secure@123"}
                                """))
                .andExpect(status().isForbidden());
        assertThat(userRepository.existsByEmail("alice@etu.univ.fr")).isFalse();
    }

    @Test
    @DisplayName("RM-AUTH-03 : seul l'Admin crée un compte (anonyme → 403, Personnel → 403)")
    void createUser_onlyAdmin() throws Exception {
        mockMvc.perform(post("/api/admin/users").contentType(MediaType.APPLICATION_JSON)
                        .content(create("anon@etu.univ.fr", null)))
                .andExpect(status().isForbidden());

        String staff = jwtService.generateToken(user("personnel.uc@univ.fr", "PERSONNEL"));
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(create("staff.made@etu.univ.fr", null)))
                .andExpect(status().isForbidden());
    }

    // ── RM-AUTH-01 — Rôle déduit du domaine quand l'Admin n'en choisit pas ───

    @Test
    @DisplayName("RM-AUTH-01 : sans rôle choisi, le rôle est déduit du domaine")
    void createUser_roleDerivedFromDomain() throws Exception {
        String[][] cases = {
                {"alice@etu.univ.fr", "ETUDIANT"},
                {"prof.dupont@univ.fr", "PROFESSEUR"},
                {"personnel.blanc@univ.fr", "PERSONNEL"},
                {"root2@admin.univ.fr", "ADMIN"},
        };
        for (String[] c : cases) {
            mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON).content(create(c[0], null)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.email").value(c[0]))
                    .andExpect(jsonPath("$.role").value(c[1]))
                    .andExpect(jsonPath("$.enabled").value(true));
        }
    }

    @Test
    @DisplayName("RM-AUTH-03 : l'Admin peut choisir le rôle (domaine accepté)")
    void createUser_roleChosenByAdmin() throws Exception {
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(create("tuteur@etu.univ.fr", "PROFESSEUR")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PROFESSEUR"));
    }

    @Test
    @DisplayName("RM-AUTH-02 : domaine non accepté → 400 ; rôle inconnu → 400 ; champs manquants → 400")
    void createUser_invalid_returns400() throws Exception {
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(create("test@gmail.com", null)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(create("x@etu.univ.fr", "ROOT")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"y@etu.univ.fr\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.firstName").exists());
    }

    @Test
    @DisplayName("RM-AUTH-03 : e-mail déjà utilisé → 409 Conflict")
    void createUser_duplicateEmail_returns409() throws Exception {
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(create("dup@etu.univ.fr", null)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(create("DUP@etu.univ.fr", null)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("RM-ADM-02 : le nouvel utilisateur choisit son mot de passe via le lien d'activation, puis se connecte")
    void createUser_invitationFlow() throws Exception {
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(create("nouveau@etu.univ.fr", null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.password").doesNotExist());

        ArgumentCaptor<String> invitation = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendAccountInvitationEmail(eq("nouveau@etu.univ.fr"), eq("Alice"), eq("ETUDIANT"),
                invitation.capture(), eq(72L));

        // Avant activation : aucun mot de passe connu ne fonctionne
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nouveau@etu.univ.fr\",\"password\":\"Secure@123\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"newPassword\":\"Choisi@2026\"}".formatted(invitation.getValue())))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nouveau@etu.univ.fr\",\"password\":\"Choisi@2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ETUDIANT"));

        // Usage unique
        mockMvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"newPassword\":\"Autre@2026\"}".formatted(invitation.getValue())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("RM-SEC-04 : la création d'un compte est journalisée")
    void createUser_isAudited() throws Exception {
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(create("audit.me@etu.univ.fr", null)))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + adminToken)
                        .param("eventType", "USER_CREATED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").value("audit.me@etu.univ.fr"));
    }

    // ── D8 — Politique de mot de passe (choix du mot de passe par l'utilisateur) ─

    @Test
    @DisplayName("D8 : mot de passe sans chiffre ou de plus de 72 caractères refusé au changement")
    void changePassword_policy() throws Exception {
        user("policy@etu.univ.fr", "ETUDIANT");
        String token = token("policy@etu.univ.fr");
        mockMvc.perform(put("/api/user/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Secure@123\",\"newPassword\":\"Password\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/user/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Secure@123\",\"newPassword\":\"%s\"}"
                                .formatted("Aa1" + "x".repeat(70))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/user/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Secure@123\",\"newPassword\":\"Campus#2026-_x\"}"))
                .andExpect(status().isOk());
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
        user("profil@etu.univ.fr", "ETUDIANT");
        mockMvc.perform(get("/api/user/profile")
                        .header("Authorization", "Bearer " + token("profil@etu.univ.fr")))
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
        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("SC-18 : route admin avec token ETUDIANT → 403")
    void adminRoute_etudiantToken_returns403() throws Exception {
        user("studrole@etu.univ.fr", "ETUDIANT");
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + token("studrole@etu.univ.fr")))
                .andExpect(status().isForbidden());
    }

    // ── Verrouillage temporaire (SC-19 / RM-AUTH-09) ─────────────────────────

    @Test
    @DisplayName("SC-19 : 5 échecs consécutifs → compte verrouillé → 401 avec message verrouillé")
    void login_fiveFailures_locksAccount() throws Exception {
        user("locktest@etu.univ.fr", "ETUDIANT");

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"locktest@etu.univ.fr","password":"WrongPass@1"}
                                    """))
                    .andExpect(status().isUnauthorized());
        }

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
