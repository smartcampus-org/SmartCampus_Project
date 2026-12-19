package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.entity.Role;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.repository.RoleRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("MainAdminService — Sprint 5 D6 (compte Admin principal)")
class MainAdminServiceTest {

    @Mock private UserRepository  userRepository;
    @Mock private RoleRepository  roleRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuditService    auditService;

    @BeforeEach
    void setUp() {
        Role admin = new Role();
        admin.setName("ADMIN");
        when(roleRepository.findByName("ADMIN")).thenReturn(Optional.of(admin));
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$hash");
    }

    private MainAdminService service(String email, String password) {
        return new MainAdminService(userRepository, roleRepository, passwordEncoder, auditService,
                email, password, "Admin", "Principal");
    }

    @Test
    @DisplayName("Adresse configurée et absente : compte ADMIN actif, adresse confirmée, journalisé")
    void creates() {
        when(userRepository.findByEmail("chef@admin.univ.fr")).thenReturn(Optional.empty());

        assertThat(service(" Chef@Admin.univ.fr ", "Secret123").ensureMainAdmin()).isTrue();

        ArgumentCaptor<User> u = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(u.capture());
        assertThat(u.getValue().getEmail()).isEqualTo("chef@admin.univ.fr");
        assertThat(u.getValue().getRole().getName()).isEqualTo("ADMIN");
        assertThat(u.getValue().isEnabled()).isTrue();
        assertThat(u.getValue().isEmailVerificationPending()).isFalse();
        assertThat(u.getValue().getPassword()).isEqualTo("$2a$hash");
        verify(auditService).log(eq(AuditLog.MAIN_ADMIN_CREATED), eq("chef@admin.univ.fr"), anyString(), eq(AuditLog.SUCCESS));
    }

    @Test
    @DisplayName("Compte déjà présent : rien n'est modifié au redémarrage")
    void existing_untouched() {
        when(userRepository.findByEmail("chef@admin.univ.fr")).thenReturn(Optional.of(new User()));
        assertThat(service("chef@admin.univ.fr", "Secret123").ensureMainAdmin()).isFalse();
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Mot de passe faible : démarrage refusé")
    void weakPassword() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service("chef@admin.univ.fr", "faible").ensureMainAdmin())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_ADMIN_PASSWORD");
    }

    @Test
    @DisplayName("Sans adresse configurée : rien n'est créé")
    void noEmail() {
        assertThat(service("", "").ensureMainAdmin()).isFalse();
        verify(userRepository, never()).save(any());
    }
}
