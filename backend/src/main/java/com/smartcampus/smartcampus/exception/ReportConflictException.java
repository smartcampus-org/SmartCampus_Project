package com.smartcampus.smartcampus.exception;

/**
 * Sprint 4 — SIGNAL — Doublon ou transition de statut interdite → 409 Conflict.
 */
public class ReportConflictException extends RuntimeException {
    public ReportConflictException(String message) {
        super(message);
    }
}
