package com.smartcampus.smartcampus.exception;

/**
 * SC-123 — Levée quand on tente de réserver une salle qui n'est pas DISPONIBLE
 * (EN_MAINTENANCE ou DESACTIVEE).
 */
public class RoomNotAvailableException extends RuntimeException {

    public RoomNotAvailableException(String roomNumber, String status) {
        super("La salle « " + roomNumber + " » ne peut pas être réservée (statut : " + status + ").");
    }
}
