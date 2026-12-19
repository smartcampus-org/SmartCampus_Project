package com.smartcampus.smartcampus.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * RM-AUTH-03 — Création d'un compte par l'Administrateur (seule voie de création d'un compte).
 * <p>
 * Aucun mot de passe n'est saisi par l'Admin (RM-ADM-02) : l'utilisateur reçoit par e-mail
 * un lien d'activation pour choisir lui-même son mot de passe.
 * Le rôle est facultatif : s'il est absent, il est déduit du domaine de l'adresse (RM-AUTH-01).
 */
public record CreateUserRequest(

        @NotBlank(message = "Le prénom est obligatoire")
        @Size(max = 100, message = "Le prénom ne peut pas dépasser 100 caractères")
        String firstName,

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        String lastName,

        @NotBlank(message = "L'e-mail est obligatoire")
        @Email(message = "L'e-mail est invalide")
        @Size(max = 150, message = "L'e-mail ne peut pas dépasser 150 caractères")
        String email,

        @Pattern(regexp = "^$|ETUDIANT|PROFESSEUR|PERSONNEL|ADMIN",
                 message = "Rôle inconnu : ETUDIANT, PROFESSEUR, PERSONNEL ou ADMIN")
        String role
) {}
