package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.ForgotPasswordRequest;
import com.smartcampus.smartcampus.dto.RoleChangeRequest;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.AdminActionNotAllowedException;
import com.smartcampus.smartcampus.repository.BookingRepository;
import com.smartcampus.smartcampus.repository.RoleRepository;
import com.smartcampus.smartcampus.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
@DisplayName("AdminUserService — Sprint 4 ADMIN (utilisateurs et rôles)")
class AdminUserServiceTest {

    @Mock private UserRepository       userRepository;
    @Mock private RoleRepository       roleRepository;
    @Mock private BookingRepository    bookingRepository;
    @Mock private BookingService       bookingService;
    @Mock private UserService          userService;
    @Mock private AuditService         auditService;
    @Mock private AuditLogQueryService auditLogQueryService;
    @Mock private NotificationService  notificationService;

    private AdminUserService service;
    private User admin;
    private User etudiant;

    private static final String ADMIN_EMAIL = "root@admin.univ.fr";

    @BeforeEach
    void setUp() {
        service = new AdminUserService(userRepository, roleRepository, bookingRepository, bookingService,
                userService, auditService, auditLogQueryService, notificationService);
        admin    = user(1L, ADMIN_EMAIL, "ADMIN");
        etudiant = user(2L, "etu@etu.univ.fr", "ETUDIANT");
        for (String r : AdminUserService.ROLES) {
            Role role = new Role();
            role.setName(r);
            when(roleRepository.findByName(r)).thenReturn(Optional.of(role));
        }
        when(userRepository.countEnabledByRole("ADMIN")).thenReturn(2L);
    }

    private User user(Long id, String email, String roleName) {
        Role role = new Role();
        role.setName(roleName);
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFirstName("Prénom");
        u.setLastName("Nom");
        u.setRole(role);
        u.setEnabled(true);
        when(userRepository.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    @Test
    @DisplayName("RM-AUTH-13 : changement de rôle journalisé, sessions coupées, utilisateur notifié")
    void changeRole_logsAndCutsSessions() {
        var res = service.changeRole(2L, new RoleChangeRequest("PROFESSEUR", "Erreur d'inscription"), ADMIN_EMAIL);

        assertThat(res.role()).isEqualTo("PROFESSEUR");
        assertThat(etudiant.getSessionsInvalidatedAt()).isNotNull();
        verify(auditService).log(eq(AuditLog.ROLE_CHANGE), eq("etu@etu.univ.fr"), contains(ADMIN_EMAIL),
                eq(AuditLog.SUCCESS), eq("role=ETUDIANT"), startsWith("role=PROFESSEUR"));
        verify(notificationService).notify(eq(etudiant), eq(NotificationType.ROLE_CHANGED), anyString(), anyString(), anyString());
        verify(bookingService, never()).releaseUserBookings(any(), anyString(), anyString(), anyBoolean());
    }

    @Test
    @DisplayName("RM-AUTH-12 : l'Admin ne modifie pas son propre rôle → 409 journalisé")
    void changeRole_self_isDenied() {
        assertThatThrownBy(() -> service.changeRole(1L, new RoleChangeRequest("ETUDIANT", null), ADMIN_EMAIL))
                .isInstanceOf(AdminActionNotAllowedException.class);
        verify(auditService).log(eq(AuditLog.ADMIN_ACTION_DENIED), eq(ADMIN_EMAIL), anyString(), eq(AuditLog.FAILURE));
        assertThat(admin.getRole().getName()).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("RM-ADM-03 : on ne retire pas le rôle du dernier Admin actif")
    void changeRole_lastAdmin_isDenied() {
        User other = user(3L, "other@admin.univ.fr", "ADMIN");
        when(userRepository.countEnabledByRole("ADMIN")).thenReturn(1L);
        assertThatThrownBy(() -> service.changeRole(3L, new RoleChangeRequest("PERSONNEL", null), ADMIN_EMAIL))
                .isInstanceOf(AdminActionNotAllowedException.class)
                .hasMessageContaining("dernier Administrateur");
        assertThat(other.getRole().getName()).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("Même rôle → 409")
    void changeRole_sameRole_isConflict() {
        assertThatThrownBy(() -> service.changeRole(2L, new RoleChangeRequest("ETUDIANT", null), ADMIN_EMAIL))
                .isInstanceOf(AdminActionNotAllowedException.class);
    }

    @Test
    @DisplayName("D7 : un utilisateur promu Admin perd ses réservations futures (l'Admin ne réserve pas)")
    void changeRole_toAdmin_releasesBookings() {
        service.changeRole(2L, new RoleChangeRequest("ADMIN", null), ADMIN_EMAIL);
        verify(bookingService).releaseUserBookings(eq(etudiant), anyString(), eq(ADMIN_EMAIL), eq(true));
    }

    @Test
    @DisplayName("RM-ADM-04/05 : désactiver coupe les sessions et libère les réservations")
    void disable_cutsSessionsAndReleasesBookings() {
        var res = service.disable(2L, "Fin de scolarité", ADMIN_EMAIL);
        assertThat(res.enabled()).isFalse();
        assertThat(etudiant.getSessionsInvalidatedAt()).isNotNull();
        verify(bookingService).releaseUserBookings(eq(etudiant), anyString(), eq(ADMIN_EMAIL), eq(false));
        verify(auditService).log(eq(AuditLog.ACCOUNT_DISABLED), eq("etu@etu.univ.fr"), contains("Fin de scolarité"),
                eq(AuditLog.SUCCESS), anyString(), anyString());
    }

    @Test
    @DisplayName("RM-ADM-04 : l'Admin ne désactive pas son propre compte")
    void disable_self_isDenied() {
        assertThatThrownBy(() -> service.disable(1L, null, ADMIN_EMAIL))
                .isInstanceOf(AdminActionNotAllowedException.class);
        assertThat(admin.isEnabled()).isTrue();
    }

    @Test
    @DisplayName("RM-ADM-03 : on ne désactive pas le dernier Admin actif")
    void disable_lastAdmin_isDenied() {
        user(3L, "other@admin.univ.fr", "ADMIN");
        when(userRepository.countEnabledByRole("ADMIN")).thenReturn(1L);
        assertThatThrownBy(() -> service.disable(3L, null, ADMIN_EMAIL))
                .isInstanceOf(AdminActionNotAllowedException.class);
    }

    @Test
    @DisplayName("Réactiver un compte désactivé notifie l'utilisateur")
    void enable_reactivates() {
        etudiant.setEnabled(false);
        assertThat(service.enable(2L, null, ADMIN_EMAIL).enabled()).isTrue();
        verify(notificationService).notify(eq(etudiant), eq(NotificationType.ACCOUNT), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("RM-ADM-06 : déverrouiller remet le compteur à zéro")
    void unlock_resetsCounter() {
        etudiant.setLocked(true);
        etudiant.setFailedLoginAttempts(5);
        etudiant.setLockedUntil(LocalDateTime.now().plusMinutes(10));

        var res = service.unlock(2L, ADMIN_EMAIL);

        assertThat(res.locked()).isFalse();
        assertThat(etudiant.getFailedLoginAttempts()).isZero();
        assertThat(etudiant.getLockedUntil()).isNull();
    }

    @Test
    @DisplayName("RM-ADM-02 : l'Admin envoie un lien de réinitialisation (jamais le mot de passe)")
    void resetLink_usesStandardFlow() {
        service.sendPasswordResetLink(2L, ADMIN_EMAIL);
        verify(userService).requestPasswordReset(new ForgotPasswordRequest("etu@etu.univ.fr"));
    }

    @Test
    @DisplayName("Un verrouillage expiré n'est plus affiché comme verrouillé")
    void effectiveLock_expired() {
        etudiant.setLocked(true);
        etudiant.setLockedUntil(LocalDateTime.now().minusMinutes(1));
        assertThat(AdminUserService.toResponse(etudiant).locked()).isFalse();
    }
}
