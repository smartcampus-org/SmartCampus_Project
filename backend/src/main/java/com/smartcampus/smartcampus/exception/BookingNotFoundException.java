package com.smartcampus.smartcampus.exception;

/**
 * SC-124 — Levée quand une réservation est introuvable par son identifiant.
 */
public class BookingNotFoundException extends RuntimeException {

    public BookingNotFoundException(Long id) {
        super("Réservation introuvable : " + id);
    }
}
