package com.smartcampus.smartcampus.exception;

/**
 * SC-127 — Levée quand le créneau demandé chevauche une réservation existante
 * dont le statut est EN_ATTENTE ou CONFIRMEE sur la même salle.
 * Les réservations ANNULEE sont ignorées par la détection.
 */
public class BookingConflictException extends RuntimeException {

    public BookingConflictException() {
        super("Ce créneau chevauche une réservation existante.");
    }
}
