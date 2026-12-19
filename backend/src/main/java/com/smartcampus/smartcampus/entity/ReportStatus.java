package com.smartcampus.smartcampus.entity;

/**
 * Sprint 4 — SIGNAL — Cycle de vie d'un signalement (RM-REP-04).
 * <pre>
 * OUVERT ──► EN_COURS ──► RESOLU
 *    └───────────────────►┘
 * </pre>
 * RESOLU est définitif.
 */
public enum ReportStatus {
    OUVERT,
    EN_COURS,
    RESOLU;

    /** RM-REP-04 — Transitions autorisées. */
    public boolean canMoveTo(ReportStatus target) {
        return switch (this) {
            case OUVERT   -> target == EN_COURS || target == RESOLU;
            case EN_COURS -> target == RESOLU;
            case RESOLU   -> false;
        };
    }
}
