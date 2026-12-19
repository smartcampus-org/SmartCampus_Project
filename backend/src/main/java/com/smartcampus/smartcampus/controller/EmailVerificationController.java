package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.service.EmailVerificationService;
import com.smartcampus.smartcampus.service.SettingsService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Sprint 5 — Routes publiques liées aux comptes.
 * <ul>
 *   <li>D6 / RM-AUTH-16 : confirmation de l'adresse d'un compte Admin, renvoi du lien.</li>
 *   <li>RM-PARAM : domaines email acceptés, utilisés pour la création des comptes par l'Admin.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Comptes", description = "Sprint 5 — Confirmation de l'adresse Admin (D6) et domaines acceptés")
public class EmailVerificationController {

    private final EmailVerificationService verificationService;
    private final SettingsService          settingsService;

    public EmailVerificationController(EmailVerificationService verificationService, SettingsService settingsService) {
        this.verificationService = verificationService;
        this.settingsService     = settingsService;
    }

    public record VerifyEmailRequest(@NotBlank(message = "Le lien est incomplet") @Size(max = 200) String token) {}

    public record ResendVerificationRequest(
            @NotBlank(message = "L'e-mail est obligatoire") @Email(message = "L'e-mail est invalide") String email) {}

    public record EmailDomain(String domain, String role) {}

    @Operation(summary = "Confirmer l'adresse d'un compte Admin (D6)",
               description = "Lien reçu par email, valable 24 h, usage unique. 400 si invalide ou expiré.")
    @PostMapping("/verify-email")
    public ResponseEntity<Map<String, String>> verify(@Valid @RequestBody VerifyEmailRequest request) {
        verificationService.verify(request.token());
        return ResponseEntity.ok(Map.of("message", "Adresse confirmée. Vous pouvez maintenant vous connecter."));
    }

    @Operation(summary = "Renvoyer le lien de confirmation (D6)",
               description = "Réponse identique que l'adresse existe ou non (RM-AUTH-08).")
    @PostMapping("/resend-verification")
    public ResponseEntity<Map<String, String>> resend(@Valid @RequestBody ResendVerificationRequest request) {
        verificationService.resend(request.email());
        return ResponseEntity.ok(Map.of("message",
                "Si ce compte attend une confirmation, un nouveau lien a été envoyé."));
    }

    @Operation(summary = "Domaines email acceptés pour les comptes",
               description = "Liste réglée par l'Administrateur (RM-PARAM). Route publique.")
    @GetMapping("/email-domains")
    public ResponseEntity<List<EmailDomain>> domains() {
        return ResponseEntity.ok(settingsService.emailDomains().entrySet().stream()
                .map(e -> new EmailDomain(e.getKey(), e.getValue())).toList());
    }
}
