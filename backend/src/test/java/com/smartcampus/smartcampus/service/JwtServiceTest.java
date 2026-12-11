package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.entity.Role;
import com.smartcampus.smartcampus.entity.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.*;

/**
 * SC-11 / RM-AUTH-06 / RM-AUTH-07 — Tests unitaires JwtService.
 */
@DisplayName("JwtService — Tests unitaires")
class JwtServiceTest {

    private JwtService          jwtService;
    private TokenBlacklistService blacklistService;

    private static final String TEST_SECRET =
            "dGVzdC1zZWNyZXQta2V5LWZvci11bml0LXRlc3RzLTMyY2hhcnMh";

    @BeforeEach
    void setUp() {
        blacklistService = new TokenBlacklistService();
        jwtService = new JwtService(blacklistService);
        ReflectionTestUtils.setField(jwtService, "secret",     TEST_SECRET);
        ReflectionTestUtils.setField(jwtService, "expiration", 1800000L); // 30 min — RM-AUTH-06
    }

    private User buildUser(String email, String role) {
        Role r = new Role();
        r.setId(1L);
        r.setName(role);
        User user = new User();
        user.setId(42L);
        user.setEmail(email);
        user.setRole(r);
        return user;
    }

    // ── Génération et validation ──────────────────────────────────────────────

    @Test
    @DisplayName("SC-11 : generateToken retourne un token non vide")
    void generateToken_returnsNonBlankToken() {
        String token = jwtService.generateToken(buildUser("alice@etu.univ.fr", "ETUDIANT"));
        assertThat(token).isNotBlank();
    }

    @Test
    @DisplayName("SC-11 : extractEmail retourne l'email encodé dans le token")
    void extractEmail_returnsCorrectEmail() {
        String token = jwtService.generateToken(buildUser("alice@etu.univ.fr", "ETUDIANT"));
        assertThat(jwtService.extractEmail(token)).isEqualTo("alice@etu.univ.fr");
    }

    @Test
    @DisplayName("SC-11 : isTokenValid → true pour un token frais")
    void isTokenValid_freshToken_returnsTrue() {
        String token = jwtService.generateToken(buildUser("admin@smartcampus.ma", "ADMIN"));
        assertThat(jwtService.isTokenValid(token)).isTrue();
    }

    @Test
    @DisplayName("SC-11 : le token contient le rôle dans les claims")
    void generateToken_containsRoleClaim() {
        String token = jwtService.generateToken(buildUser("admin@smartcampus.ma", "ADMIN"));
        assertThat(jwtService.extractClaims(token).get("role", String.class)).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("SC-11 : isTokenValid → false pour un token expiré")
    void isTokenValid_expiredToken_returnsFalse() {
        JwtService expiredService = new JwtService(blacklistService);
        ReflectionTestUtils.setField(expiredService, "secret",     TEST_SECRET);
        ReflectionTestUtils.setField(expiredService, "expiration", 0L);

        String token = expiredService.generateToken(buildUser("test@etu.univ.fr", "ETUDIANT"));
        assertThat(jwtService.isTokenValid(token)).isFalse();
    }

    @Test
    @DisplayName("SC-11 : isTokenValid → false pour un token falsifié")
    void isTokenValid_tamperedToken_returnsFalse() {
        assertThat(jwtService.isTokenValid("not.a.valid.token")).isFalse();
    }

    // ── Blacklist JWT (RM-AUTH-07) ────────────────────────────────────────────

    @Test
    @DisplayName("RM-AUTH-07 : token révoqué → isTokenValid retourne false")
    void revokeToken_blacklistsToken_invalidatesIt() {
        String token = jwtService.generateToken(buildUser("alice@etu.univ.fr", "ETUDIANT"));
        assertThat(jwtService.isTokenValid(token)).isTrue();

        jwtService.revokeToken(token);

        assertThat(jwtService.isTokenValid(token)).isFalse();
    }

    @Test
    @DisplayName("RM-AUTH-07 : token non révoqué reste valide")
    void nonRevokedToken_remainsValid() {
        String token1 = jwtService.generateToken(buildUser("alice@etu.univ.fr",  "ETUDIANT"));
        String token2 = jwtService.generateToken(buildUser("bob@admin.univ.fr",  "ADMIN"));

        jwtService.revokeToken(token1);

        assertThat(jwtService.isTokenValid(token1)).isFalse();
        assertThat(jwtService.isTokenValid(token2)).isTrue();
    }

    @Test
    @DisplayName("RM-AUTH-07 : révoquer un token invalide ne lève pas d'exception")
    void revokeToken_invalidToken_doesNotThrow() {
        assertThatNoException().isThrownBy(() ->
                jwtService.revokeToken("invalid.token.here"));
    }
}
