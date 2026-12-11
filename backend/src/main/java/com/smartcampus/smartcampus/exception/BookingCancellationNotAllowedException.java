package com.smartcampus.smartcampus.exception;

/**
 * SC-126 — Levée quand on tente d'annuler une réservation qui ne peut plus l'être :
 * réservation passée (startTime < now) ou déjà annulée.
 */
public class BookingCancellationNotAllowedException extends RuntimeException {

    public BookingCancellationNotAllowedException(String reason) {
        super(reason);
    }
}
