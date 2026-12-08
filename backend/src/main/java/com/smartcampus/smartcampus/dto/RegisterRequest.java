package com.smartcampus.smartcampus.dto;

import com.smartcampus.smartcampus.exception.InvalidEmailDomainException;
import jakarta.validation.constraints.*;

/**
 * SC-15 / RM-AUTH-01 — Inscription.
 * <p>
 * Le rôle est attribué automatiquement selon le domaine et le préfixe de l'email :
 * <ul>
 *   <li>{@code @etu.univ.fr}             → ETUDIANT</li>
 *   <li>{@code prof.xxx@univ.fr}         → PROFESSEUR (préfixe "prof.")</li>
 *   <li>{@code personnel.xxx@univ.fr}    → PERSONNEL  (préfixe "personnel.")</li>
 *   <li>{@code @admin.univ.fr}           → ADMIN</li>
 *   <li>{@code admin@smartcampus.ma}     → ADMIN    (legacy)</li>
 *   <li>{@code personnel@smartcampus.ma} → PERSONNEL (legacy)</li>
 *   <li>{@code professeur@smartcampus.ma}→ PROFESSEUR (legacy)</li>
 *   <li>{@code xxx@smartcampus.ma}       → ETUDIANT  (legacy par défaut)</li>
 *   <li>Tout autre domaine               → {@link InvalidEmailDomainException} (RM-AUTH-02)</li>
 * </ul>
 * Le champ {@code role} n'est pas fourni par le client.
 */
public record RegisterRequest(

        @NotBlank(message = "Le prénom est obligatoire")
        @Size(max = 100, message = "Le prénom ne peut pas dépasser 100 caractères")
        String firstName,

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
        String lastName,

        @NotBlank(message = "L'e-mail est obligatoire")
        @Email(message = "L'e-mail est invalide")
        @Pattern(
            regexp = "^[a-zA-Z0-9._%+\\-]+@(etu\\.univ\\.fr|univ\\.fr|admin\\.univ\\.fr|smartcampus\\.ma)$",
            message = "Seuls les e-mails institutionnels sont acceptés (@etu.univ.fr, @univ.fr, @admin.univ.fr, @smartcampus.ma)"
        )
        String email,

        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(min = 8, message = "Le mot de passe doit contenir au moins 8 caractères")
        @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&])[A-Za-z\\d@$!%*?&]{8,}$",
            message = "Le mot de passe doit contenir au moins une majuscule, une minuscule, un chiffre et un caractère spécial (@$!%*?&)"
        )
        String password

) {
    /**
     * RM-AUTH-01 — Détermine le rôle à partir du domaine et du préfixe de l'email.
     * RM-AUTH-02 — Lève {@link InvalidEmailDomainException} si le domaine n'est pas reconnu.
     *
     * @return le nom du rôle (ETUDIANT, PROFESSEUR, PERSONNEL, ADMIN)
     * @throws InvalidEmailDomainException si le domaine n'est pas institutionnel
     */
    public String resolveRole() {
        if (email == null) throw new InvalidEmailDomainException("(null)");

        String lower  = email.toLowerCase();
        String local  = lower.substring(0, lower.indexOf('@'));
        String domain = lower.substring(lower.indexOf('@') + 1);

        return switch (domain) {

            // ── Domaines institutionnels univ.fr ─────────────────────────────
            case "etu.univ.fr"   -> "ETUDIANT";
            case "admin.univ.fr" -> "ADMIN";

            case "univ.fr" -> {
                // préfixe "personnel." → PERSONNEL, "prof." → PROFESSEUR
                if (local.startsWith("personnel.")) yield "PERSONNEL";
                if (local.startsWith("prof."))      yield "PROFESSEUR";
                yield "PROFESSEUR";           // @univ.fr sans préfixe → PROFESSEUR
            }

            // ── Domaine legacy @smartcampus.ma ───────────────────────────────
            case "smartcampus.ma" -> switch (local) {
                case "admin"      -> "ADMIN";
                case "personnel"  -> "PERSONNEL";
                case "professeur" -> "PROFESSEUR";
                default           -> "ETUDIANT";
            };

            // ── Tout autre domaine : RM-AUTH-02 ──────────────────────────────
            default -> throw new InvalidEmailDomainException(email);
        };
    }
}
