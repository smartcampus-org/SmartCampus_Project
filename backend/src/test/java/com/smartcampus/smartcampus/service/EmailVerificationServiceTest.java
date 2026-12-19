package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.entity.EmailVerificationToken;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.exception.InvalidOrExpiredTokenException;
import com.smartcampus.smartcampus.repository.EmailVerificationTokenRepository;
import com.smartcampus.smartcampus.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("EmailVerificationService — Sprint 5 D6")
class EmailVerificationServiceTest {

    @Mock private EmailVerificationTokenRepository tokenRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmailService   emailService;
    @Mock private AuditService   auditService;

    private EmailVerificationService service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new EmailVerificationService(tokenRepository, userRepository, emailService, auditService);
        admin = new User();
        admin.setId(9L);
        admin.setEmail("new@admin.univ.fr");
        admin.setFirstName("Nadia");
    }

    @Test
    @DisplayName("Démarrage : compte en attente, ancien lien annulé, email envoyé, seule l'empreinte stockée")
    void start() {
        service.startVerification(admin);

        assertThat(admin.isEmailVerificationPending()).isTrue();
        verify(tokenRepository).invalidateForUser(eq(9L), any());
        ArgumentCaptor<String> raw = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendAdminVerificationEmail(eq("new@admin.univ.fr"), eq("Nadia"), raw.capture(), eq(24L));
        ArgumentCaptor<EmailVerificationToken> saved = ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(tokenRepository).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(EmailVerificationService.hash(raw.getValue()))
                .isNotEqualTo(raw.getValue()).hasSize(64);
        assertThat(saved.getValue().getExpiresAt()).isAfter(LocalDateTime.now().plusHours(23));
    }

    private EmailVerificationToken token(String raw, LocalDateTime expires, LocalDateTime used) {
        EmailVerificationToken t = new EmailVerificationToken();
        t.setUser(admin);
        t.setTokenHash(EmailVerificationService.hash(raw));
        t.setExpiresAt(expires);
        t.setUsedAt(used);
        when(tokenRepository.findByTokenHash(t.getTokenHash())).thenReturn(Optional.of(t));
        return t;
    }

    @Test
    @DisplayName("Lien valide : adresse confirmée, lien utilisé, journalisé")
    void verify_ok() {
        admin.setEmailVerificationPending(true);
        EmailVerificationToken t = token("abc", LocalDateTime.now().plusHours(1), null);

        service.verify("abc");

        assertThat(admin.isEmailVerificationPending()).isFalse();
        assertThat(t.getUsedAt()).isNotNull();
        verify(auditService).log(eq(AuditLog.EMAIL_VERIFIED), eq("new@admin.univ.fr"), anyString(),
                eq(AuditLog.SUCCESS), anyString(), anyString());
    }

    @Test
    @DisplayName("Lien expiré, déjà utilisé ou inconnu → 400")
    void verify_invalid() {
        token("expired", LocalDateTime.now().minusMinutes(1), null);
        token("used", LocalDateTime.now().plusHours(1), LocalDateTime.now());
        for (String raw : new String[]{"expired", "used", "unknown", " "}) {
            assertThatThrownBy(() -> service.verify(raw)).isInstanceOf(InvalidOrExpiredTokenException.class);
        }
    }

    @Test
    @DisplayName("Renvoi : seulement pour un compte en attente ; rien ne se passe sinon")
    void resend() {
        when(userRepository.findByEmail("new@admin.univ.fr")).thenReturn(Optional.of(admin));
        service.resend("new@admin.univ.fr");
        verify(emailService, never()).sendAdminVerificationEmail(anyString(), anyString(), anyString(), anyLong());

        admin.setEmailVerificationPending(true);
        service.resend("new@admin.univ.fr");
        service.resend("inconnu@admin.univ.fr");
        verify(emailService, times(1)).sendAdminVerificationEmail(anyString(), anyString(), anyString(), anyLong());
    }
}
