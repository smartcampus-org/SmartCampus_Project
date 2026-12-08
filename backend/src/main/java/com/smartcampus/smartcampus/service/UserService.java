package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.entity.PasswordResetToken;
import com.smartcampus.smartcampus.entity.Role;
import com.smartcampus.smartcampus.entity.User;
import com.smartcampus.smartcampus.exception.*;
import com.smartcampus.smartcampus.repository.PasswordResetTokenRepository;
import com.smartcampus.smartcampus.repository.RoleRepository;
import com.smartcampus.smartcampus.repository.UserRepository;

import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * SC-15  — Inscription avec e-mail institutionnel (rôle automatique RM-AUTH-01)
 * SC-17  — Réinitialisation de mot de passe (token 30 min, usage unique RM-AUTH-11)
 * SC-18  — Accès selon le rôle
 * SC-19  — Verrouillage temporaire 15 min après 5 échecs (RM-AUTH-09)
 * SC-20  — Profil utilisateur
 * SC-21  — Changement de mot de passe
 * SC-94  — Journal d'audit avec états avant/après (RM-SEC-05)
 * RM-AUTH-10 — Compteur réinitialisé après connexion réussie
 * RM-AUTH-11 — Token reset valide 30 min, usage unique
 */
@Service
public class UserService {

    private static final int    MAX_FAILED_ATTEMPTS          = 5;      // RM-AUTH-09
    private static final long   LOCK_DURATION_MINUTES        = 15;     // RM-AUTH-09
    private static final long   RESET_TOKEN_VALIDITY_MINUTES = 30;     // RM-AUTH-11

    private final UserRepository              userRepository;
    private final RoleRepository              roleRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder             passwordEncoder;
    private final EmailService                emailService;
    private final AuditService                auditService;

    public UserService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordResetTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            EmailService emailService,
            @Lazy AuditService auditService
    ) {
        this.userRepository  = userRepository;
        this.roleRepository  = roleRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService    = emailService;
        this.auditService    = auditService;
    }

    // -------------------------------------------------------------------------
    // SC-86 — Inscription
    // -------------------------------------------------------------------------
    @Transactional
    public UserProfileResponse register(RegisterRequest request) {

        if (userRepository.existsByEmail(request.email())) {
            throw new EmailAlreadyUsedException();
        }

        // RM-AUTH-01 — rôle attribué automatiquement selon le domaine email
        String roleName = request.resolveRole();
        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new RoleNotFoundException(roleName));

        User user = new User();
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setEmail(request.email());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(role);
        user.setEnabled(true);
        user.setLocked(false);
        user.setFailedLoginAttempts(0);

        userRepository.save(user);
        emailService.sendWelcomeEmail(user.getEmail(), user.getFirstName());

        auditService.log(AuditLog.REGISTER, user.getEmail(),
                "Nouveau compte créé avec le rôle " + roleName, AuditLog.SUCCESS);

        return toProfileResponse(user);
    }

    // -------------------------------------------------------------------------
    // SC-19 / RM-AUTH-09 — Gestion des échecs de connexion (verrouillage temporaire)
    // -------------------------------------------------------------------------
    @Transactional
    public void handleFailedLogin(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            int before   = user.getFailedLoginAttempts();
            int attempts = before + 1;
            user.setFailedLoginAttempts(attempts);

            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setLocked(true);
                user.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_DURATION_MINUTES));

                auditService.log(AuditLog.ACCOUNT_LOCKED, email,
                        "Compte verrouillé 15 min après " + attempts + " échecs",
                        AuditLog.FAILURE,
                        "locked=false, attempts=" + before,
                        "locked=true, lockedUntil=" + user.getLockedUntil());
            }
            userRepository.save(user);
        });
    }

    @Transactional
    public void handleSuccessfulLogin(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            String before = "attempts=" + user.getFailedLoginAttempts()
                          + ", locked=" + user.isLocked();
            user.setFailedLoginAttempts(0);  // RM-AUTH-10
            user.setLocked(false);
            user.setLockedUntil(null);
            userRepository.save(user);

            if (!before.equals("attempts=0, locked=false")) {
                auditService.log(AuditLog.ACCOUNT_UNLOCKED, email,
                        "Compteur réinitialisé après connexion réussie",
                        AuditLog.SUCCESS, before, "attempts=0, locked=false");
            }
        });
    }

    /**
     * RM-AUTH-09 — Vérifie si le compte est actuellement verrouillé.
     * Déverrouille automatiquement si le délai est expiré.
     */
    @Transactional
    public boolean isAccountLocked(String email) {
        return userRepository.findByEmail(email).map(user -> {
            if (!user.isLocked()) return false;
            if (user.getLockedUntil() != null && LocalDateTime.now().isAfter(user.getLockedUntil())) {
                // Déverrouillage automatique
                user.setLocked(false);
                user.setLockedUntil(null);
                user.setFailedLoginAttempts(0);
                userRepository.save(user);
                return false;
            }
            return true;
        }).orElse(false);
    }

    // -------------------------------------------------------------------------
    // SC-88 — Réinitialisation du mot de passe
    // SC-101 — Ne révèle jamais si l'e-mail existe
    // -------------------------------------------------------------------------
    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request) {
        userRepository.findByEmail(request.email()).ifPresent(user -> {
            tokenRepository.deleteByUser(user);

            PasswordResetToken resetToken = new PasswordResetToken();
            resetToken.setToken(UUID.randomUUID().toString());
            resetToken.setUser(user);
            resetToken.setExpiresAt(LocalDateTime.now().plusMinutes(RESET_TOKEN_VALIDITY_MINUTES));
            resetToken.setUsed(false);
            tokenRepository.save(resetToken);

            emailService.sendPasswordResetEmail(user.getEmail(), resetToken.getToken());

            auditService.log(AuditLog.PASSWORD_RESET_REQUEST, user.getEmail(),
                    "Demande de réinitialisation de mot de passe", AuditLog.SUCCESS);
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetToken resetToken = tokenRepository
                .findByToken(request.token())
                .orElseThrow(InvalidOrExpiredTokenException::new);

        if (resetToken.isExpired() || resetToken.isUsed()) {
            throw new InvalidOrExpiredTokenException();
        }

        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setLocked(false);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);

        resetToken.setUsed(true);
        tokenRepository.save(resetToken);

        auditService.log(AuditLog.PASSWORD_RESET_SUCCESS, user.getEmail(),
                "Mot de passe réinitialisé avec succès", AuditLog.SUCCESS);
    }

    // -------------------------------------------------------------------------
    // SC-90 — Profil & changement de mot de passe
    // -------------------------------------------------------------------------
    public UserProfileResponse getProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException(email));
        return toProfileResponse(user);
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException(email));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new InvalidCredentialsException();
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        auditService.log(AuditLog.PASSWORD_CHANGE, email,
                "Mot de passe modifié depuis le profil", AuditLog.SUCCESS);
    }

    // -------------------------------------------------------------------------
    private UserProfileResponse toProfileResponse(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getRole().getName()
        );
    }
}
