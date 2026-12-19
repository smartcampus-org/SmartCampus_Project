package com.smartcampus.smartcampus.exception;

/**
 * Règle métier de réservation non respectée (délai, statut, liste d'attente…) → 400 Bad Request.
 */
public class BookingRuleException extends RuntimeException {
    public BookingRuleException(String message) {
        super(message);
    }
}
