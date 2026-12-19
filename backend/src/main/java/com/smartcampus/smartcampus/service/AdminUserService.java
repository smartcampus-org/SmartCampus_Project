package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.AdminActionNotAllowedException;
import com.smartcampus.smartcampus.exception.RoleNotFoundException;
import com.smartcampus.smartcampus.exception.UserNotFoundException;
import com.smartcampus.smartcampus.repository.BookingRepository;
import com.smartcampus.smartcampus.repository.RoleRepository;
import com.smartcampus.smartcampus.repository.UserRepository;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sprint 4 — ADMIN — Gestion des utilisateurs et des rôles.
 * <ul>
 *   <li>RM-AUTH-03 : l'Admin est le seul à créer des comptes (plus d'inscription publique) ;
 *       le nouvel utilisateur reçoit un lien d'activation pour choisir son mot de passe.</li>
 *   <li>RM-ADM-01 : liste paginée avec recherche (nom, email), filtre par rôle et par état
 *       (ACTIF, DESACTIVE, VERROUILLE) ; fiche avec les dernières actions du journal.</li>
 *   <li>RM-ADM-02 : l'Admin ne voit jamais un mot de passe ; il envoie un lien de réinitialisation
 *       (30 min, usage unique — RM-AUTH-11).</li>
 *   <li>RM-ADM-03 : il reste toujours au moins un Administrateur actif.</li>
 *   <li>RM-ADM-04 : désactiver un compte coupe ses sessions ; la connexion est ensuite refusée
 *       avec le message générique (RM-AUTH-08). L'Admin ne se désactive pas lui-même.</li>
 *   <li>RM-ADM-05 : un compte désactivé ou devenu Admin libère ses réservations futures et
 *       ses listes d'attente (créneaux proposés à la liste d'attente, D2).</li>
 *   <li>RM-ADM-06 : déverrouiller remet le compteur d'échecs à zéro.</li>
 *   <li>RM-AUTH-12 : l'Admin ne modifie pas son propre rôle. RM-AUTH-13 : changement journalisé
 *       (avant/après) et sessions de l'utilisateur coupées. RM-AUTH-14 : routes réservées à l'Admin.</li>
 *   <li>Chaque action est journalisée (RM-SEC-04/05) ; une tentative refusée l'est aussi.</li>
 * </ul>
 */
@Service
public class AdminUserService {

    public static final List<String> ROLES = List.of("ETUDIANT", "PROFESSEUR", "PERSONNEL", "ADMIN");
    static final String ADMIN = "ADMIN";

    private final UserRepository      userRepository;
    private final RoleRepository      roleRepository;
    private final BookingRepository   bookingRepository;
    private final BookingService      bookingService;
    private final UserService         userService;
    private final AuditService        auditService;
    private final AuditLogQueryService auditLogQueryService;
    private final NotificationService notificationService;

    public AdminUserService(UserRepository userRepository,
                            RoleRepository roleRepository,
                            BookingRepository bookingRepository,
                            BookingService bookingService,
                            UserService userService,
                            AuditService auditService,
                            AuditLogQueryService auditLogQueryService,
                            NotificationService notificationService) {
        this.userRepository       = userRepository;
        this.roleRepository       = roleRepository;
        this.bookingRepository    = bookingRepository;
        this.bookingService       = bookingService;
        this.userService          = userService;
        this.auditService         = auditService;
        this.auditLogQueryService = auditLogQueryService;
        this.notificationService  = notificationService;
    }

    // ── RM-ADM-01 — Consultation ─────────────────────────────────────────────

    /** Filtre d'état de la liste. */
    public enum AccountState { ACTIF, DESACTIVE, VERROUILLE }

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> search(String query, String role, AccountState state, Pageable pageable) {
        return userRepository.findAll(spec(query, role, state, LocalDateTime.now()), pageable)
                .map(AdminUserService::toResponse);
    }

    @Transactional(readOnly = true)
    public AdminUserDetailResponse getDetail(Long id) {
        User user = getOrThrow(id);
        return new AdminUserDetailResponse(
                toResponse(user),
                bookingRepository.countByUserId(user.getId()),
                auditLogQueryService.recentFor(user.getEmail()));
    }

    // ── RM-AUTH-03 — Création d'un compte (seul l'Admin crée des comptes) ────

    @Transactional
    public AdminUserResponse create(CreateUserRequest request, String actorEmail) {
        return toResponse(userService.createAccount(request, actorEmail));
    }

    // ── RM-ADM-04 / 05 — Désactivation, réactivation ─────────────────────────

    @Transactional
    public AdminUserResponse disable(Long id, String reason, String actorEmail) {
        User user = getOrThrow(id);
        if (user.getEmail().equalsIgnoreCase(actorEmail)) {
            deny(actorEmail, "désactiver son propre compte");
        }
        if (!user.isEnabled()) {
            throw new AdminActionNotAllowedException("Ce compte est déjà désactivé.");
        }
        ensureAnotherActiveAdmin(user, actorEmail, "désactiver le dernier Administrateur actif");

        user.setEnabled(false);
        user.setSessionsInvalidatedAt(LocalDateTime.now());
        userRepository.save(user);

        String why = "compte désactivé par l'administration";
        int cancelled = bookingService.releaseUserBookings(user, why, actorEmail, false);

        auditService.log(AuditLog.ACCOUNT_DISABLED, user.getEmail(),
                "Compte désactivé par " + actorEmail + suffix(reason)
                        + (cancelled > 0 ? " — " + cancelled + " réservation(s) annulée(s)" : ""),
                AuditLog.SUCCESS, "enabled=true", "enabled=false, sessions coupées");
        return toResponse(user);
    }

    @Transactional
    public AdminUserResponse enable(Long id, String reason, String actorEmail) {
        User user = getOrThrow(id);
        if (user.isEnabled()) {
            throw new AdminActionNotAllowedException("Ce compte est déjà actif.");
        }
        user.setEnabled(true);
        userRepository.save(user);

        auditService.log(AuditLog.ACCOUNT_ENABLED, user.getEmail(),
                "Compte réactivé par " + actorEmail + suffix(reason),
                AuditLog.SUCCESS, "enabled=false", "enabled=true");
        notificationService.notify(user, NotificationType.ACCOUNT, "Votre compte est réactivé",
                "Votre compte SmartCampus a été réactivé par l'administration. Vous pouvez de nouveau vous connecter.",
                "/dashboard");
        return toResponse(user);
    }

    // ── RM-ADM-06 — Déverrouillage ───────────────────────────────────────────

    @Transactional
    public AdminUserResponse unlock(Long id, String actorEmail) {
        User user = getOrThrow(id);
        String before = "locked=" + user.isLocked() + ", attempts=" + user.getFailedLoginAttempts()
                + ", lockedUntil=" + user.getLockedUntil();
        user.setLocked(false);
        user.setLockedUntil(null);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);

        auditService.log(AuditLog.ACCOUNT_UNLOCKED, user.getEmail(),
                "Compte déverrouillé par " + actorEmail, AuditLog.SUCCESS,
                before, "locked=false, attempts=0");
        return toResponse(user);
    }

    // ── RM-ADM-02 — Lien de réinitialisation ─────────────────────────────────

    @Transactional
    public void sendPasswordResetLink(Long id, String actorEmail) {
        User user = getOrThrow(id);
        if (!user.isEnabled()) {
            throw new AdminActionNotAllowedException("Réactivez le compte avant d'envoyer un lien de réinitialisation.");
        }
        userService.requestPasswordReset(new ForgotPasswordRequest(user.getEmail()));
        auditService.log(AuditLog.PASSWORD_RESET_REQUEST, user.getEmail(),
                "Lien de réinitialisation envoyé par " + actorEmail, AuditLog.SUCCESS);
    }

    // ── RM-AUTH-12 / 13 / 14 — Changement de rôle ────────────────────────────

    @Transactional
    public AdminUserResponse changeRole(Long id, RoleChangeRequest request, String actorEmail) {
        User user = getOrThrow(id);
        String newRole = request.role().toUpperCase(Locale.ROOT);
        String oldRole = user.getRole().getName();

        if (user.getEmail().equalsIgnoreCase(actorEmail)) {
            deny(actorEmail, "modifier son propre rôle");                       // RM-AUTH-12
        }
        if (newRole.equals(oldRole)) {
            throw new AdminActionNotAllowedException("L'utilisateur a déjà le rôle " + newRole + ".");
        }
        if (ADMIN.equals(oldRole)) {
            ensureAnotherActiveAdmin(user, actorEmail, "retirer le rôle du dernier Administrateur actif");
        }

        Role role = roleRepository.findByName(newRole).orElseThrow(() -> new RoleNotFoundException(newRole));
        user.setRole(role);
        user.setSessionsInvalidatedAt(LocalDateTime.now());                     // RM-AUTH-13
        userRepository.save(user);

        int cancelled = 0;
        if (ADMIN.equals(newRole)) {
            // D7 — l'Admin ne réserve pas : ses créneaux sont libérés
            cancelled = bookingService.releaseUserBookings(user,
                    "votre compte est passé Administrateur (l'Admin ne réserve pas)", actorEmail, true);
        }

        auditService.log(AuditLog.ROLE_CHANGE, user.getEmail(),
                "Rôle modifié par " + actorEmail + suffix(request.reason())
                        + (cancelled > 0 ? " — " + cancelled + " réservation(s) annulée(s)" : ""),
                AuditLog.SUCCESS, "role=" + oldRole, "role=" + newRole + ", sessions coupées");

        notificationService.notify(user, NotificationType.ROLE_CHANGED, "Votre rôle a changé",
                "Votre rôle SmartCampus est passé de " + oldRole + " à " + newRole
                        + ". Reconnectez-vous pour accéder à vos nouveaux écrans.", "/dashboard");
        return toResponse(user);
    }

    // ── Interne ──────────────────────────────────────────────────────────────

    /** RM-ADM-03 — Refuse si {@code target} est le dernier Administrateur actif. */
    private void ensureAnotherActiveAdmin(User target, String actorEmail, String action) {
        if (ADMIN.equals(target.getRole().getName()) && target.isEnabled()
                && userRepository.countEnabledByRole(ADMIN) <= 1) {
            deny(actorEmail, action);
        }
    }

    private void deny(String actorEmail, String action) {
        auditService.log(AuditLog.ADMIN_ACTION_DENIED, actorEmail,
                "Action refusée : " + action, AuditLog.FAILURE);
        throw new AdminActionNotAllowedException("Action interdite : " + action + ".");
    }

    private User getOrThrow(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(String.valueOf(id)));
    }

    private static String suffix(String reason) {
        return reason != null && !reason.isBlank() ? " — motif : " + reason.trim() : "";
    }

    static boolean effectivelyLocked(User u, LocalDateTime now) {
        return u.isLocked() && (u.getLockedUntil() == null || u.getLockedUntil().isAfter(now));
    }

    static AdminUserResponse toResponse(User u) {
        LocalDateTime now = LocalDateTime.now();
        boolean locked = effectivelyLocked(u, now);
        return new AdminUserResponse(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(),
                u.getRole().getName(), u.isEnabled(), locked, locked ? u.getLockedUntil() : null,
                u.getFailedLoginAttempts(), u.getLastLoginAt(), u.getCreatedAt(),
                u.isEmailVerificationPending());
    }

    static Specification<User> spec(String query, String role, AccountState state, LocalDateTime now) {
        return (root, cq, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (query != null && !query.isBlank()) {
                String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                p.add(cb.or(
                        cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("firstName")), like),
                        cb.like(cb.lower(root.get("lastName")), like)));
            }
            if (role != null && !role.isBlank()) {
                p.add(cb.equal(root.get("role").get("name"), role.trim().toUpperCase(Locale.ROOT)));
            }
            if (state != null) {
                Predicate lockedNow = cb.and(cb.isTrue(root.get("locked")),
                        cb.or(cb.isNull(root.get("lockedUntil")),
                              cb.greaterThan(root.get("lockedUntil"), now)));
                switch (state) {
                    case DESACTIVE  -> p.add(cb.isFalse(root.get("enabled")));
                    case VERROUILLE -> p.add(lockedNow);
                    case ACTIF      -> p.add(cb.and(cb.isTrue(root.get("enabled")), cb.not(lockedNow)));
                }
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
    }
}
