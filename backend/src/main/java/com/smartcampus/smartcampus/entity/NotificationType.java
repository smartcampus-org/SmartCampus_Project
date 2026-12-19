package com.smartcampus.smartcampus.entity;

/**
 * Sprint 4 — NOTIF — Nature d'une notification (in-app + email).
 */
public enum NotificationType {
    /** Demande d'un Étudiant enregistrée (EN_ATTENTE) ou réservation directe confirmée. */
    BOOKING_CREATED,
    /** D3 — Demande confirmée par le Personnel. */
    BOOKING_CONFIRMED,
    /** D3 — Demande refusée (avec motif). */
    BOOKING_REJECTED,
    /** D5 — Demande expirée sans décision. */
    BOOKING_EXPIRED,
    /** D1 — Réservation annulée (salle en maintenance ou désactivée, compte désactivé). */
    BOOKING_CANCELLED,
    /** D2 — Un créneau attendu s'est libéré : une réservation a été créée. */
    WAITLIST_SERVED,
    /** D2 — Inscription sur liste d'attente fermée (salle indisponible). */
    WAITLIST_CANCELLED,
    /** SIGNAL — Le statut d'un signalement a changé. */
    REPORT_STATUS_CHANGED,
    /** ADMIN — Rôle du compte modifié. */
    ROLE_CHANGED,
    /** ADMIN — Compte réactivé, déverrouillé, etc. */
    ACCOUNT
}
