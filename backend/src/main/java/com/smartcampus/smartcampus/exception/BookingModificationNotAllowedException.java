package com.smartcampus.smartcampus.exception;

/**
 * SC-125 — Levée quand on tente de modifier une réservation qui ne peut plus l'être :
 * réservation passée (startTime < now), déjà CONFIRMEE, ou déjà ANNULEE.
 */
public class BookingModificationNotAllowedException extends RuntimeException {

    public BookingModificationNotAllowedException(String reason) {
        super(reason);
    }
}
