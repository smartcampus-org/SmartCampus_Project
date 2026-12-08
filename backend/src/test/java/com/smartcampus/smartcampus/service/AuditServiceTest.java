package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.repository.AuditLogRepository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

/**
 * RM-SEC-05 / RM-SEC-06 — Tests unitaires AuditService.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AuditService — Tests unitaires")
class AuditServiceTest {

    @Mock  private AuditLogRepository auditLogRepository;
    @InjectMocks private AuditService  auditService;

    // ── Masquage email (RM-SEC-06) ────────────────────────────────────────────

    @ParameterizedTest
    @CsvSource({
        "alice@etu.univ.fr,       a***@etu.univ.fr",
        "bob@admin.univ.fr,       b***@admin.univ.fr",
        "admin@smartcampus.ma,    a***@smartcampus.ma",
        "a@etu.univ.fr,           a***@etu.univ.fr",
        "null,                    ***",
    })
    @DisplayName("RM-SEC-06 : maskEmail masque correctement la partie locale")
    void maskEmail_masksLocalPart(String email, String expected) {
        String input = "null".equals(email) ? null : email.trim();
        assertThat(AuditService.maskEmail(input)).isEqualTo(expected.trim());
    }

    // ── Enregistrement avec état avant/après (RM-SEC-05) ─────────────────────

    @Test
    @DisplayName("RM-SEC-05 : log avec beforeState/afterState → sauvegardé en base")
    void log_withBeforeAfterState_savesBothFields() {
        auditService.log(
                AuditLog.ACCOUNT_LOCKED,
                "alice@etu.univ.fr",
                "Compte verrouillé",
                AuditLog.FAILURE,
                "locked=false, attempts=4",
                "locked=true, lockedUntil=2026-12-03T15:00"
        );

        verify(auditLogRepository).save(argThat(entry ->
                "locked=false, attempts=4".equals(entry.getBeforeState()) &&
                "locked=true, lockedUntil=2026-12-03T15:00".equals(entry.getAfterState())
        ));
    }

    @Test
    @DisplayName("RM-SEC-05 : log simple → beforeState et afterState null")
    void log_simple_nullStates() {
        auditService.log(
                AuditLog.LOGIN_SUCCESS,
                "bob@etu.univ.fr",
                "Connexion réussie",
                AuditLog.SUCCESS
        );

        verify(auditLogRepository).save(argThat(entry ->
                entry.getBeforeState() == null &&
                entry.getAfterState()  == null
        ));
    }

    @Test
    @DisplayName("RM-SEC-04 : ip address récupérée et stockée")
    void log_setsIpAddress() {
        auditService.log(AuditLog.LOGOUT, "user@etu.univ.fr", "Déconnexion", AuditLog.SUCCESS);

        verify(auditLogRepository).save(argThat(entry ->
                entry.getIpAddress() != null
        ));
    }
}
