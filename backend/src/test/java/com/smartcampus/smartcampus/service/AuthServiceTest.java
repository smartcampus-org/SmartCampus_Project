package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.AuthResponse;
import com.smartcampus.smartcampus.dto.LoginRequest;
import com.smartcampus.smartcampus.entity.Role;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.exception.AccountLockedException;
import com.smartcampus.smartcampus.exception.InvalidCredentialsException;
import com.smartcampus.smartcampus.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * SC-11 / SC-19 / RM-AUTH-09 — Tests unitaires AuthService.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService — Tests unitaires")
class AuthServiceTest {

    @Mock private UserRepository  userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService      jwtService;
    @Mock private UserService     userService;
    @Mock private AuditService    auditService;

    @InjectMocks
    private AuthService authService;

    private User validUser;

    @BeforeEach
    void setUp() {
        Role role = new Role();
        role.setId(1L);
        role.setName("ETUDIANT");

        validUser = new User();
        validUser.setId(1L);
        validUser.setFirstName("Test");
        validUser.setLastName("User");
        validUser.setEmail("test@etu.univ.fr");
        validUser.setPassword("$2a$10$hashedPassword");
        validUser.setRole(role);
        validUser.setEnabled(true);
        validUser.setLocked(false);
        validUser.setLockedUntil(null);
        validUser.setFailedLoginAttempts(0);
    }

    // ── Connexion réussie ────────────────────────────────────────────────────

    @Test
    @DisplayName("SC-11 : connexion réussie → retourne AuthResponse avec token")
    void login_validCredentials_returnsAuthResponse() {
        LoginRequest request = new LoginRequest("test@etu.univ.fr", "Password@1");

        when(userRepository.findByEmail("test@etu.univ.fr"))
                .thenReturn(Optional.of(validUser));
        when(userService.isAccountLocked("test@etu.univ.fr")).thenReturn(false);
        when(passwordEncoder.matches("Password@1", validUser.getPassword()))
                .thenReturn(true);
        when(jwtService.generateToken(validUser)).thenReturn("mocked.jwt.token");

        AuthResponse response = authService.login(request);

        assertThat(response.accessToken()).isEqualTo("mocked.jwt.token");
        assertThat(response.email()).isEqualTo("test@etu.univ.fr");
        assertThat(response.role()).isEqualTo("ETUDIANT");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        verify(userService).handleSuccessfulLogin("test@etu.univ.fr");
    }

    // ── Anti-énumération (RM-AUTH-08) ────────────────────────────────────────

    @Test
    @DisplayName("RM-AUTH-08 : e-mail inconnu → même message qu'un mauvais mdp")
    void login_unknownEmail_genericMessage() {
        LoginRequest request = new LoginRequest("ghost@etu.univ.fr", "Password@1");
        when(userRepository.findByEmail("ghost@etu.univ.fr")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email ou mot de passe incorrect");
    }

    @Test
    @DisplayName("RM-AUTH-08 : mauvais mot de passe → même message que e-mail inconnu")
    void login_wrongPassword_genericMessage() {
        LoginRequest request = new LoginRequest("test@etu.univ.fr", "Wrong@1");
        when(userRepository.findByEmail("test@etu.univ.fr")).thenReturn(Optional.of(validUser));
        when(userService.isAccountLocked("test@etu.univ.fr")).thenReturn(false);
        when(passwordEncoder.matches("Wrong@1", validUser.getPassword())).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email ou mot de passe incorrect");
        verify(userService).handleFailedLogin("test@etu.univ.fr");
    }

    // ── Verrouillage temporaire (RM-AUTH-09) ─────────────────────────────────

    @Test
    @DisplayName("RM-AUTH-09 : compte verrouillé temporairement → AccountLockedException")
    void login_temporarilyLockedAccount_throwsAccountLocked() {
        validUser.setLocked(true);
        validUser.setLockedUntil(LocalDateTime.now().plusMinutes(10));
        LoginRequest request = new LoginRequest("test@etu.univ.fr", "Password@1");

        when(userRepository.findByEmail("test@etu.univ.fr")).thenReturn(Optional.of(validUser));
        when(userService.isAccountLocked("test@etu.univ.fr")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(AccountLockedException.class);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    @DisplayName("RM-AUTH-09 : verrou expiré → connexion autorisée")
    void login_expiredLock_allowsLogin() {
        validUser.setLocked(false);  // déverrouillé automatiquement par isAccountLocked()
        validUser.setLockedUntil(null);
        LoginRequest request = new LoginRequest("test@etu.univ.fr", "Password@1");

        when(userRepository.findByEmail("test@etu.univ.fr")).thenReturn(Optional.of(validUser));
        when(userService.isAccountLocked("test@etu.univ.fr")).thenReturn(false);
        when(passwordEncoder.matches("Password@1", validUser.getPassword())).thenReturn(true);
        when(jwtService.generateToken(validUser)).thenReturn("token");

        AuthResponse response = authService.login(request);
        assertThat(response.accessToken()).isEqualTo("token");
    }

    // ── Compte désactivé ─────────────────────────────────────────────────────

    @Test
    @DisplayName("SC-18 : compte disabled → InvalidCredentialsException")
    void login_disabledAccount_throwsInvalidCredentials() {
        validUser.setEnabled(false);
        LoginRequest request = new LoginRequest("test@etu.univ.fr", "Password@1");
        when(userRepository.findByEmail("test@etu.univ.fr")).thenReturn(Optional.of(validUser));
        when(userService.isAccountLocked("test@etu.univ.fr")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    // ── Audit ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("SC-94 : connexion réussie → audit LOGIN_SUCCESS loggé")
    void login_success_auditLogged() {
        LoginRequest request = new LoginRequest("test@etu.univ.fr", "Password@1");
        when(userRepository.findByEmail("test@etu.univ.fr")).thenReturn(Optional.of(validUser));
        when(userService.isAccountLocked("test@etu.univ.fr")).thenReturn(false);
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);
        when(jwtService.generateToken(validUser)).thenReturn("token");

        authService.login(request);

        verify(auditService).log(eq("LOGIN_SUCCESS"), eq("test@etu.univ.fr"), anyString(), eq("SUCCESS"));
    }

    @Test
    @DisplayName("SC-94 : échec connexion → audit LOGIN_FAILURE loggé")
    void login_failure_auditLogged() {
        LoginRequest request = new LoginRequest("test@etu.univ.fr", "Wrong@1");
        when(userRepository.findByEmail("test@etu.univ.fr")).thenReturn(Optional.of(validUser));
        when(userService.isAccountLocked("test@etu.univ.fr")).thenReturn(false);
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(auditService).log(eq("LOGIN_FAILURE"), eq("test@etu.univ.fr"), anyString(), eq("FAILURE"));
    }
}
