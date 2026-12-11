package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.AuthResponse;
import com.smartcampus.smartcampus.dto.LoginRequest;
import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.service.AuditService;
import com.smartcampus.smartcampus.service.AuthService;
import com.smartcampus.smartcampus.service.JwtService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * SC-11 / SC-16 / SC-79 — Endpoints d'authentification.
 * RM-AUTH-07 — Révocation JWT à la déconnexion.
 * RM-AUTH-08 — Messages d'erreur génériques (anti-énumération).
 * RM-AUTH-09 — Verrouillage temporaire 15 min après 5 échecs.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentification", description = "Connexion, déconnexion et gestion des tokens JWT")
public class AuthController {

    private final AuthService  authService;
    private final AuditService auditService;
    private final JwtService   jwtService;

    public AuthController(AuthService authService, AuditService auditService,
                          JwtService jwtService) {
        this.authService  = authService;
        this.auditService = auditService;
        this.jwtService   = jwtService;
    }

    @Operation(
        summary = "Connexion (SC-11)",
        description = """
            Authentifie un utilisateur par email et mot de passe.

            En cas de succès, retourne un token JWT valide **30 minutes** (RM-AUTH-06).
            Le token contient : email, userId, rôle.

            **Règles de sécurité :**
            - Le message d'erreur est identique que l'email soit inconnu ou le mot de passe incorrect (RM-AUTH-08)
            - Après **5 échecs consécutifs**, le compte est verrouillé **15 minutes** (RM-AUTH-09)
            - Le verrouillage se lève automatiquement après expiration
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Connexion réussie — token JWT retourné"),
        @ApiResponse(responseCode = "400", description = "Données invalides — email ou mot de passe manquant",
                     content = @Content(schema = @Schema(example = "{\"email\":\"L'e-mail est obligatoire\"}"))),
        @ApiResponse(responseCode = "401", description = "Identifiants incorrects ou compte verrouillé",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Email ou mot de passe incorrect\"}")))
    })
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @Operation(
        summary = "Déconnexion (SC-16 / RM-AUTH-07)",
        description = """
            Révoque le token JWT côté serveur en l'ajoutant à la blacklist.

            Toute requête ultérieure avec ce token retournera **401 Unauthorized**.

            **Limite connue :** la blacklist est en mémoire — les tokens révoqués
            sont perdus au redémarrage de l'application (voir docs/CDC.md § Limites connues).

            Le token à révoquer est lu depuis l'en-tête `Authorization: Bearer <token>`.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Déconnexion réussie — token révoqué",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Déconnexion réussie\"}"))),
        @ApiResponse(responseCode = "403", description = "Token absent ou invalide",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Forbidden\"}")))
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            Authentication authentication,
            HttpServletRequest request) {

        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            jwtService.revokeToken(authHeader.substring(7));
        }

        String email = authentication != null ? authentication.getName() : "anonymous";
        auditService.log(AuditLog.LOGOUT, email, "Déconnexion + révocation JWT", AuditLog.SUCCESS);
        return ResponseEntity.ok(Map.of("message", "Déconnexion réussie"));
    }
}
