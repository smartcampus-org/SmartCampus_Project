package com.smartcampus.smartcampus.exception;

/**
 * Sprint 5 — D6 / RM-AUTH-16 — Connexion d'un compte Admin dont l'adresse n'est pas confirmée.
 * Levée seulement après un mot de passe correct, pour ne rien révéler aux autres (RM-AUTH-08).
 */
public class EmailNotVerifiedException extends RuntimeException {
    public EmailNotVerifiedException() {
        super("Confirmez d'abord votre adresse email : un lien de confirmation vous a été envoyé.");
    }
}
