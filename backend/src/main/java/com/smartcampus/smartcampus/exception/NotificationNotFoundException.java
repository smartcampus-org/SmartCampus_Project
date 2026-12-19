package com.smartcampus.smartcampus.exception;

/**
 * Sprint 4 — NOTIF — Notification introuvable (ou appartenant à un autre utilisateur) → 404.
 */
public class NotificationNotFoundException extends RuntimeException {
    public NotificationNotFoundException(Long id) {
        super("Notification introuvable : " + id);
    }
}
