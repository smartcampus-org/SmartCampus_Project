package com.smartcampus.smartcampus.exception;

/**
 * D2 — Inscription impossible sur la liste d'attente (déjà inscrit, déjà réservé) → 409 Conflict.
 */
public class WaitlistConflictException extends RuntimeException {
    public WaitlistConflictException(String message) {
        super(message);
    }
}
