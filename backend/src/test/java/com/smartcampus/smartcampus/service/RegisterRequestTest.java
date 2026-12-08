package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.RegisterRequest;
import com.smartcampus.smartcampus.exception.InvalidEmailDomainException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.*;

/**
 * SC-15 / RM-AUTH-01 / RM-AUTH-02 — Tests unitaires de resolveRole().
 */
@DisplayName("RegisterRequest.resolveRole() — Tests unitaires")
class RegisterRequestTest {

    private RegisterRequest req(String email) {
        return new RegisterRequest("Test", "User", email, "Password@1");
    }

    // ── Cas valides ──────────────────────────────────────────────────────────

    @Test
    @DisplayName("RM-AUTH-01 : @etu.univ.fr → ETUDIANT")
    void resolveRole_etuUnivFr_returnsEtudiant() {
        assertThat(req("alice@etu.univ.fr").resolveRole()).isEqualTo("ETUDIANT");
    }

    @Test
    @DisplayName("RM-AUTH-01 : prof.xxx@univ.fr → PROFESSEUR")
    void resolveRole_profPrefixUnivFr_returnsProfesseur() {
        assertThat(req("prof.dupont@univ.fr").resolveRole()).isEqualTo("PROFESSEUR");
    }

    @Test
    @DisplayName("RM-AUTH-01 : personnel.xxx@univ.fr → PERSONNEL")
    void resolveRole_personnelPrefixUnivFr_returnsPersonnel() {
        assertThat(req("personnel.martin@univ.fr").resolveRole()).isEqualTo("PERSONNEL");
    }

    @Test
    @DisplayName("RM-AUTH-01 : @admin.univ.fr → ADMIN")
    void resolveRole_adminUnivFr_returnsAdmin() {
        assertThat(req("root@admin.univ.fr").resolveRole()).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("RM-AUTH-01 : @univ.fr sans préfixe → PROFESSEUR (défaut)")
    void resolveRole_univFrNoPrefix_returnsProfesseur() {
        assertThat(req("dupont@univ.fr").resolveRole()).isEqualTo("PROFESSEUR");
    }

    // ── Cas legacy @smartcampus.ma ───────────────────────────────────────────

    @ParameterizedTest
    @CsvSource({
        "admin@smartcampus.ma,         ADMIN",
        "personnel@smartcampus.ma,     PERSONNEL",
        "professeur@smartcampus.ma,    PROFESSEUR",
        "etudiant@smartcampus.ma,      ETUDIANT",
        "anyone@smartcampus.ma,        ETUDIANT",
    })
    @DisplayName("RM-AUTH-01 : domaine @smartcampus.ma legacy")
    void resolveRole_smartcampusMa_legacy(String email, String expected) {
        assertThat(req(email.trim()).resolveRole()).isEqualTo(expected.trim());
    }

    // ── Cas invalides — RM-AUTH-02 ───────────────────────────────────────────

    @Test
    @DisplayName("RM-AUTH-02 : domaine inconnu → InvalidEmailDomainException")
    void resolveRole_unknownDomain_throwsException() {
        assertThatThrownBy(() -> req("user@gmail.com").resolveRole())
                .isInstanceOf(InvalidEmailDomainException.class)
                .hasMessageContaining("gmail.com");
    }

    @Test
    @DisplayName("RM-AUTH-02 : domaine entreprise → InvalidEmailDomainException")
    void resolveRole_companyDomain_throwsException() {
        assertThatThrownBy(() -> req("bob@company.fr").resolveRole())
                .isInstanceOf(InvalidEmailDomainException.class);
    }
}
