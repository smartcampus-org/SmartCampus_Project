package com.smartcampus.smartcampus.exception;

/**
 * D1 / RG-PERS-05 — Changement de statut d'une salle bloqué par des réservations → 409 Conflict.
 * <ul>
 *   <li>réservation en cours : refus définitif tant qu'elle n'est pas terminée ;</li>
 *   <li>réservations futures : le Personnel doit confirmer ({@code confirmCancellation=true}),
 *       elles sont alors annulées et les utilisateurs prévenus.</li>
 * </ul>
 */
public class RoomHasBookingsException extends RuntimeException {

    private final int futureBookings;

    public RoomHasBookingsException(String message, int futureBookings) {
        super(message);
        this.futureBookings = futureBookings;
    }

    public int getFutureBookings() {
        return futureBookings;
    }
}
