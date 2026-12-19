package com.smartcampus.smartcampus.exception;

/**
 * SC-88 — Token de réinitialisation invalide, expiré ou déjà utilisé.
 */
public class InvalidOrExpiredTokenException extends RuntimeException {

    public InvalidOrExpiredTokenException() {
        super("Le lien de réinitialisation est invalide ou a expiré");
    }

    /** Sprint 5 — D6 : même erreur pour le lien de confirmation d'adresse. */
    public InvalidOrExpiredTokenException(String message) {
        super(message);
    }
}
