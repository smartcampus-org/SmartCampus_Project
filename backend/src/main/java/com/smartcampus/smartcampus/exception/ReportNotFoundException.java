package com.smartcampus.smartcampus.exception;

/**
 * Sprint 4 — SIGNAL — Signalement introuvable (ou non visible pour l'utilisateur) → 404.
 */
public class ReportNotFoundException extends RuntimeException {
    public ReportNotFoundException(Long id) {
        super("Signalement introuvable : " + id);
    }
}
