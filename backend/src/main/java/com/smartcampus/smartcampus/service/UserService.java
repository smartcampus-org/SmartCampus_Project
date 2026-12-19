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
 * RM-AUTH-03 — Création des comptes par l'Administrateur uniquement (rôle suggéré RM-AUTH-01)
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
    private SettingsService                   settingsService;
    private EmailVerificationService          emailVerificationService;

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

    /** Sprint 5 — RM-PARAM : domaines email réglables par l'Admin. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSettingsService(@Lazy SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    /** Sprint 5 — D6 : confirmation de l'adresse des comptes Admin. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setEmailVerificationService(@Lazy EmailVerificationService emailVerificationService) {
        this.emailVerificationService = emailVerificationService;
    }

    // -------------------------------------------------------------------------
    // RM-AUTH-03 — Création d'un compte par l'Administrateur (plus d'inscription publique)
    // -------------------------------------------------------------------------

    /** Durée de validité du lien d'activation envoyé au nouvel utilisateur. */
    public static final long INVITATION_VALIDITY_HOURS = 72;

    /**
     * Crée un compte au nom de l'Administrateur.
     * <ul>
     *   <li>RM-AUTH-02 : le domaine de l'adresse doit être accepté.</li>
     *   <li>RM-AUTH-01 : sans rôle choisi, le rôle est déduit du domaine.</li>
     *   <li>RM-ADM-02 : l'Admin ne connaît jamais le mot de passe. Le compte reçoit un mot de passe
     *       aléatoire inutilisable et un lien d'activation (72 h, usage unique) pour choisir le sien.</li>
     * </ul>
     */
    @Transactional
    public User createAccount(CreateUserRequest request, String actorEmail) {
        String email = request.email().trim().toLowerCase(java.util.Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyUsedException();
        }

        java.util.Map<String, String> domains = settingsService != null
                ? settingsService.emailDomains() : EmailDomainPolicy.DEFAULT_DOMAINS;
        String suggested = EmailDomainPolicy.resolveRole(email, domains);          // RM-AUTH-02
        String roleName  = request.role() != null && !request.role().isBlank()
                ? request.role().trim().toUpperCase(java.util.Locale.ROOT) : suggested;
        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new RoleNotFoundException(roleName));

        User user = new User();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setRole(role);
        user.setEnabled(true);
        user.setLocked(false);
        user.setFailedLoginAttempts(0);
        // Le lien d'activation, reçu sur cette adresse, vaut confirmation de l'adresse (D6)
        user.setEmailVerificationPending(false);
        userRepository.save(user);

        PasswordResetToken invitation = new PasswordResetToken();
        invitation.setToken(UUID.randomUUID().toString());
        invitation.setUser(user);
        invitation.setExpiresAt(LocalDateTime.now().plusHours(INVITATION_VALIDITY_HOURS));
        invitation.setUsed(false);
        tokenRepository.save(invitation);

        emailService.sendAccountInvitationEmail(user.getEmail(), user.getFirstName(), roleName,
                invitation.getToken(), INVITATION_VALIDITY_HOURS);

        auditService.log(AuditLog.USER_CREATED, user.getEmail(),
                "Compte créé par " + actorEmail + " avec le rôle " + roleName
                        + " — lien d'activation envoyé", AuditLog.SUCCESS,
                null, "role=" + roleName + ", enabled=true");
        return user;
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
            user.setLastLoginAt(LocalDateTime.now());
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
                user.getRole().getName(),
                user.isEmailVerificationPending()
        );
    }
}
