package com.smartcampus.smartcampus.exception;

/**
 * RM-AUTH-02 — Domaine d'email non institutionnel refusé à l'inscription.
 */
public class InvalidEmailDomainException extends RuntimeException {
    public InvalidEmailDomainException(String email) {
        super("Domaine email non autorisé : " + email
              + ". Utilisez un email institutionnel (@etu.univ.fr, @univ.fr, @admin.univ.fr).");
    }
}
