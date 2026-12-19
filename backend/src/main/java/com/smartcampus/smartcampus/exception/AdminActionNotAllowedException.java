package com.smartcampus.smartcampus.exception;

/**
 * Sprint 4 — ADMIN — Action d'administration interdite → 409 Conflict.
 * Exemples : modifier son propre rôle (RM-AUTH-12), désactiver son propre compte,
 * retirer le dernier Administrateur actif (RM-ADM-03).
 */
public class AdminActionNotAllowedException extends RuntimeException {
    public AdminActionNotAllowedException(String message) {
        super(message);
    }
}
