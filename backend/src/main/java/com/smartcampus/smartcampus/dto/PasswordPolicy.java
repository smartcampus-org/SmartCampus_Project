package com.smartcampus.smartcampus.dto;

/**
 * Décision D8 — Règle unique du mot de passe, partagée par l'inscription,
 * la réinitialisation et le changement de mot de passe.
 * <p>
 * Au moins 8 caractères (72 au plus, limite de BCrypt), avec au moins une majuscule,
 * une minuscule et un chiffre. Le symbole est facultatif et tous les caractères sont acceptés.
 */
public final class PasswordPolicy {

    private PasswordPolicy() {}

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 72;

    public static final String REGEX = "^(?=.*\\p{Ll})(?=.*\\p{Lu})(?=.*\\d).{8,72}$";

    public static final String SIZE_MESSAGE =
            "Le mot de passe doit contenir entre 8 et 72 caractères";

    public static final String MESSAGE =
            "Le mot de passe doit contenir au moins 8 caractères, dont une majuscule, une minuscule et un chiffre";
}
