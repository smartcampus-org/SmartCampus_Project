package com.smartcampus.smartcampus.exception;

/**
 * SC-123 — Levée quand le créneau demandé chevauche une réservation existante
 * (CONFIRMEE ou EN_ATTENTE) sur la même salle.
 */
public class BookingConflictException extends RuntimeException {

    public BookingConflictException(String roomNumber) {
        super("La salle « " + roomNumber + " » est déjà réservée sur ce créneau.");
    }
}
