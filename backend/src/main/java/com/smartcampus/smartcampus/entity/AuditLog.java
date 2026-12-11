package com.smartcampus.smartcampus.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * SC-94 / RM-SEC-05 — Journal d'audit des événements de sécurité.
 * <p>
 * Enregistre chaque tentative de connexion, déconnexion, inscription,
 * changement de mot de passe, verrouillage, etc.
 * <p>
 * RM-SEC-05 — Chaque entrée contient :
 * <ul>
 *   <li>utilisateur (email masqué en log)</li>
 *   <li>type d'action (eventType)</li>
 *   <li>date/heure (createdAt)</li>
 *   <li>adresse IP (ipAddress)</li>
 *   <li>état avant (beforeState) et après (afterState) si applicable</li>
 *   <li>résultat (SUCCESS / FAILURE)</li>
 * </ul>
 * RM-SEC-06 — Les données personnelles ne sont pas loggées en clair dans les logs console.
 */
@Entity
@Table(name = "audit_logs", indexes = {
        @Index(name = "idx_audit_email",      columnList = "email"),
        @Index(name = "idx_audit_event_type", columnList = "event_type"),
        @Index(name = "idx_audit_created_at", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Type d'événement : LOGIN_SUCCESS, LOGIN_FAILURE, LOGOUT, REGISTER, etc. */
    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    /**
     * E-mail concerné.
     * RM-SEC-06 — Stocké en base, masqué dans les logs console (a***@domain).
     */
    @Column(length = 150)
    private String email;

    /** Adresse IP du client (IPv4 ou IPv6, max 45 caractères pour IPv6). */
    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    /** Message descriptif lisible (ex: "Compte verrouillé après 5 échecs"). */
    @Column(length = 255)
    private String details;

    /**
     * RM-SEC-05 — État avant l'action (ex: "locked=false, attempts=4").
     * Null si non applicable.
     */
    @Column(name = "before_state", length = 255)
    private String beforeState;

    /**
     * RM-SEC-05 — État après l'action (ex: "locked=true, lockedUntil=2026-12-03T15:00").
     * Null si non applicable.
     */
    @Column(name = "after_state", length = 255)
    private String afterState;

    /** Résultat : SUCCESS ou FAILURE. */
    @Column(nullable = false, length = 10)
    private String outcome;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    // ── Types d'événements ───────────────────────────────────────────────────
    public static final String LOGIN_SUCCESS          = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILURE          = "LOGIN_FAILURE";
    public static final String ACCOUNT_LOCKED         = "ACCOUNT_LOCKED";
    public static final String ACCOUNT_UNLOCKED       = "ACCOUNT_UNLOCKED";
    public static final String LOGOUT                 = "LOGOUT";
    public static final String REGISTER               = "REGISTER";
    public static final String PASSWORD_RESET_REQUEST = "PASSWORD_RESET_REQUEST";
    public static final String PASSWORD_RESET_SUCCESS = "PASSWORD_RESET_SUCCESS";
    public static final String PASSWORD_CHANGE        = "PASSWORD_CHANGE";
    public static final String STATUS_CHANGE          = "STATUS_CHANGE";

    // ── Résultats ────────────────────────────────────────────────────────────
    public static final String SUCCESS = "SUCCESS";
    public static final String FAILURE = "FAILURE";
}
