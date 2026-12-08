package com.smartcampus.smartcampus.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * SC-79 / TECH-1 — Configuration OpenAPI / Swagger UI.
 * <p>
 * Accessible à : {@code http://localhost:8083/swagger-ui.html}
 * <p>
 * Sprint 2 : ajout des modules Salles, Bâtiments, Équipements, Export CSV.
 * Sprint 2 finalisation : annotation complète de tous les endpoints.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI smartCampusOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SmartCampus API")
                        .description("""
                                API REST de la plateforme SmartCampus — Gestion de campus universitaire.

                                ## Modules
                                - 🔐 **Authentification** — Connexion JWT, inscription, réinitialisation de mot de passe
                                - 👤 **Utilisateur** — Profil, changement de mot de passe
                                - 🏛️ **Bâtiments** — CRUD des bâtiments du campus
                                - 🚪 **Salles** — Catalogue, recherche, statuts, historique, statistiques
                                - 🖥️ **Équipements** — Gestion par salle
                                - 📤 **Export** — Catalogue CSV

                                ## Authentification
                                Cliquez sur **Authorize** 🔒 et entrez votre token JWT (sans le préfixe `Bearer`).
                                Obtenez un token via `POST /api/auth/login`.

                                ## Codes d'erreur communs
                                | Code | Signification |
                                |------|--------------|
                                | 400  | Données invalides (validation) |
                                | 401  | Non authentifié — token absent, invalide ou révoqué |
                                | 403  | Accès refusé — rôle insuffisant |
                                | 404  | Ressource introuvable ou non visible pour ce rôle |
                                | 409  | Conflit — doublon ou transition de statut interdite |

                                ## Rôles
                                | Rôle | Droits |
                                |------|--------|
                                | ADMIN | Tous les droits |
                                | PERSONNEL | Gestion des salles, bâtiments et équipements |
                                | PROFESSEUR | Lecture (DISPONIBLE + OCCUPEE uniquement) |
                                | ETUDIANT | Lecture (DISPONIBLE + OCCUPEE uniquement) |
                                """)
                        .version("2.1.0")
                        .contact(new Contact()
                                .name("Équipe SmartCampus")
                                .email("contact@smartcampus.ma"))
                        .license(new License()
                                .name("Usage interne — SmartCampus")))
                .servers(List.of(
                        new Server()
                                .url("http://localhost:8083")
                                .description("Serveur de développement local")
                ))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("""
                                                Token JWT obtenu via `POST /api/auth/login`.
                                                Durée de validité : 30 minutes (RM-AUTH-06).
                                                Entrez uniquement la valeur du token, sans le préfixe 'Bearer'.
                                                """)));
    }
}
