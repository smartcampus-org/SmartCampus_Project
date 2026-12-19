package com.smartcampus.smartcampus.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "users",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_users_email",
            columnNames = "email"
        )
    }
)
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(nullable = false, length = 150)
    private String email;

    @Column(nullable = false, length = 255)
    private String password;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(nullable = false)
    private boolean locked = false;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts = 0;

    /** RM-AUTH-09 — Date/heure de déverrouillage automatique (null = pas verrouillé). */
    @Column(name = "locked_until")
    private LocalDateTime lockedUntil;

    /** Sprint 4 — ADMIN — Dernière connexion réussie (fiche utilisateur). */
    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    /**
     * Sprint 4 — RM-AUTH-13 / RM-ADM-04 — Tout JWT émis avant cette date est refusé
     * (changement de rôle, désactivation du compte). Null = aucune invalidation.
     */
    @Column(name = "sessions_invalidated_at")
    private LocalDateTime sessionsInvalidatedAt;

    /**
     * Sprint 5 — D6 / RM-AUTH-16 — Vrai tant qu'un compte Admin créé par inscription n'a pas
     * confirmé son adresse email : la connexion est refusée jusqu'à la confirmation.
     * Les comptes existants valent false (colonne ajoutée avec la valeur 0).
     */
    @Column(name = "email_verification_pending", nullable = false)
    private boolean emailVerificationPending = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();

        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}