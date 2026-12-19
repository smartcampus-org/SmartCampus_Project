package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.entity.RoomStatus;
import com.smartcampus.smartcampus.entity.RoomType;
import com.smartcampus.smartcampus.service.RoomService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * SC-40 / SC-41 / SC-42 / SC-43 — Consultation et recherche des salles.
 * SC-44 / SC-45 / SC-46 / SC-47 — Gestion des salles (ADMIN/PERSONNEL).
 * SC-50                          — Statistiques d'occupation.
 * SC-79 / TECH-1                 — Documentation OpenAPI/Swagger.
 * RM-ROOM-06                     — Visibilité filtrée selon le rôle.
 * RM-ROOM-09                     — Soft delete via DESACTIVEE.
 */
@RestController
@RequestMapping("/api/rooms")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Salles", description = "Catalogue des salles : consultation, recherche, gestion des statuts et des équipements")
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    // =========================================================================
    // Consultation — SC-40 / SC-41 / SC-42 / SC-43
    // =========================================================================

    @Operation(
        summary = "Lister toutes les salles (paginé)",
        description = """
            Retourne la liste paginée des salles.

            **Visibilité selon le rôle (RM-ROOM-06) :**
            - ETUDIANT / PROFESSEUR : ne voient pas les salles DESACTIVEE (D10)
            - PERSONNEL / ADMIN : voient tous les statuts
            - OCCUPEE est calculé à partir des réservations confirmées en cours (D1)

            Paramètres de pagination : `page`, `size`, `sort`
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Liste retournée avec succès"),
        @ApiResponse(responseCode = "401", description = "Non authentifié — token JWT absent ou invalide",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}"))),
        @ApiResponse(responseCode = "403", description = "Accès refusé",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Forbidden\"}")))
    })
    @GetMapping
    public ResponseEntity<Page<RoomSummaryResponse>> findAll(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable,
            Authentication authentication) {
        return ResponseEntity.ok(roomService.findAll(pageable, extractRole(authentication)));
    }

    @Operation(
        summary = "Salles disponibles (SC-40)",
        description = """
            Retourne uniquement les salles avec statut `DISPONIBLE`.

            Équivalent de `/api/rooms/search?status=DISPONIBLE` mais sans pagination.
            Utile pour les dashboards et les sélecteurs de salle.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Liste des salles disponibles"),
        @ApiResponse(responseCode = "401", description = "Non authentifié",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}")))
    })
    @GetMapping("/available")
    public ResponseEntity<List<RoomSummaryResponse>> findAvailable() {
        return ResponseEntity.ok(roomService.findAvailable());
    }

    @Operation(
        summary = "Statistiques d'occupation (SC-50)",
        description = """
            Retourne les statistiques globales d'occupation des salles :
            - Compteurs par statut (total, disponible, occupée, maintenance, désactivée)
            - Taux de disponibilité (% salles DISPONIBLE sur salles actives)
            - Détail par bâtiment

            Accessible à tous les rôles authentifiés.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Statistiques calculées et retournées"),
        @ApiResponse(responseCode = "401", description = "Non authentifié",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}")))
    })
    @GetMapping("/stats")
    public ResponseEntity<RoomStatsResponse> getStats() {
        return ResponseEntity.ok(roomService.getStats());
    }

    @Operation(
        summary = "Rechercher des salles (SC-41)",
        description = """
            Recherche multi-critères avec filtres optionnels et pagination.

            Tous les paramètres sont optionnels et combinables (ET logique).

            **Filtres disponibles :**
            - `keyword` : texte libre cherché dans le numéro, le nom et le bâtiment
            - `status` : DISPONIBLE | OCCUPEE | EN_MAINTENANCE | DESACTIVEE
            - `type` : AMPHITHEATRE | SALLE_TP | SALLE_COURS | LABORATOIRE | SALLE_REUNION | BUREAU | AUTRE
            - `buildingId` : identifiant du bâtiment
            - `minCapacity` : capacité minimale requise

            **Note RM-ROOM-06 :** les statuts EN_MAINTENANCE et DESACTIVEE sont filtrés
            automatiquement pour les rôles ETUDIANT et PROFESSEUR.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Résultats de recherche retournés (page vide si aucun résultat)"),
        @ApiResponse(responseCode = "401", description = "Non authentifié",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}")))
    })
    @GetMapping("/search")
    public ResponseEntity<Page<RoomSummaryResponse>> search(
            @Parameter(description = "Texte libre — cherché dans le numéro, le nom et le bâtiment")
            @RequestParam(required = false) String keyword,

            @Parameter(description = "Filtre par statut")
            @RequestParam(required = false) RoomStatus status,

            @Parameter(description = "Filtre par type de salle")
            @RequestParam(required = false) RoomType type,

            @Parameter(description = "Filtre par identifiant de bâtiment")
            @RequestParam(required = false) Long buildingId,

            @Parameter(description = "Capacité minimale requise (nombre de places)")
            @RequestParam(required = false) Integer minCapacity,

            @ParameterObject @PageableDefault(size = 20) Pageable pageable,
            Authentication authentication
    ) {
        return ResponseEntity.ok(roomService.search(
                keyword, status, type, buildingId, minCapacity, pageable,
                extractRole(authentication)));
    }

    @Operation(
        summary = "Détail complet d'une salle (SC-42 / SC-43)",
        description = """
            Retourne la fiche complète d'une salle : informations générales,
            liste des équipements et statut courant.

            **Règle RM-ROOM-06 :**
            - ETUDIANT / PROFESSEUR : si la salle est DESACTIVEE → 404 ; EN_MAINTENANCE reste visible (D10)
            - PERSONNEL / ADMIN : toutes les salles sont accessibles
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Salle trouvée — fiche complète retournée"),
        @ApiResponse(responseCode = "401", description = "Non authentifié",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}"))),
        @ApiResponse(responseCode = "403", description = "Accès refusé",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Forbidden\"}"))),
        @ApiResponse(responseCode = "404", description = "Salle introuvable ou non visible pour ce rôle",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Salle introuvable avec l'id : 42\"}")))
    })
    @GetMapping("/{id}")
    public ResponseEntity<RoomDetailResponse> findById(
            @Parameter(description = "Identifiant de la salle", example = "1")
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(roomService.findById(id, extractRole(authentication)));
    }

    // =========================================================================
    // Gestion — SC-44 / SC-45 / SC-46 (ADMIN/PERSONNEL uniquement)
    // =========================================================================

    @Operation(
        summary = "Créer une salle (SC-44)",
        description = """
            Crée une nouvelle salle dans le catalogue.

            **Règles :**
            - Le numéro de salle doit être unique dans le bâtiment (RM-ROOM-01)
            - La capacité doit être > 0
            - Le statut par défaut est DISPONIBLE (RM-ROOM-02)

            **Accès :** ADMIN et PERSONNEL uniquement.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Salle créée avec succès"),
        @ApiResponse(responseCode = "400", description = "Données invalides — voir le détail des erreurs de validation",
                     content = @Content(schema = @Schema(example = "{\"roomNumber\":\"Le numéro est obligatoire\"}"))),
        @ApiResponse(responseCode = "401", description = "Non authentifié",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}"))),
        @ApiResponse(responseCode = "403", description = "Accès refusé — rôle insuffisant (ETUDIANT/PROFESSEUR)",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Forbidden\"}"))),
        @ApiResponse(responseCode = "404", description = "Bâtiment introuvable",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Bâtiment introuvable avec l'id : 5\"}"))),
        @ApiResponse(responseCode = "409", description = "Numéro de salle déjà utilisé dans ce bâtiment",
                     content = @Content(schema = @Schema(example = "{\"message\":\"La salle A101 existe déjà dans le bâtiment A\"}")))
    })
    @PostMapping
    public ResponseEntity<RoomDetailResponse> create(@Valid @RequestBody RoomRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roomService.create(request));
    }

    @Operation(
        summary = "Modifier une salle (SC-45)",
        description = """
            Met à jour les informations d'une salle existante.

            **Règles :**
            - L'unicité (numéro + bâtiment) est vérifiée si le numéro ou le bâtiment change
            - Les équipements sont conservés si la capacité est modifiée

            **Accès :** ADMIN et PERSONNEL uniquement.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Salle mise à jour avec succès"),
        @ApiResponse(responseCode = "400", description = "Données invalides"),
        @ApiResponse(responseCode = "401", description = "Non authentifié"),
        @ApiResponse(responseCode = "403", description = "Accès refusé — rôle insuffisant"),
        @ApiResponse(responseCode = "404", description = "Salle ou bâtiment introuvable"),
        @ApiResponse(responseCode = "409", description = "Numéro de salle déjà utilisé dans ce bâtiment")
    })
    @PutMapping("/{id}")
    public ResponseEntity<RoomDetailResponse> update(
            @Parameter(description = "Identifiant de la salle", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody RoomRequest request) {
        return ResponseEntity.ok(roomService.update(id, request));
    }

    @Operation(
        summary = "Désactiver une salle (SC-46 / RM-ROOM-09)",
        description = """
            Désactive la salle en passant son statut à `DESACTIVEE`.

            **Important :** il n'y a pas de suppression physique (RM-ROOM-09).
            La salle reste en base de données, visible uniquement par ADMIN et PERSONNEL.
            Le changement est tracé dans l'historique (RM-ROOM-08).

            **Accès :** ADMIN et PERSONNEL uniquement.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Salle désactivée avec succès",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Salle désactivée avec succès\"}"))),
        @ApiResponse(responseCode = "401", description = "Non authentifié"),
        @ApiResponse(responseCode = "403", description = "Accès refusé — rôle insuffisant"),
        @ApiResponse(responseCode = "404", description = "Salle introuvable",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Salle introuvable avec l'id : 42\"}")))
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(
            @Parameter(description = "Identifiant de la salle", example = "1")
            @PathVariable Long id,
            Authentication authentication) {
        roomService.delete(id, authentication.getName());
        return ResponseEntity.ok(Map.of("message", "Salle désactivée avec succès"));
    }

    // =========================================================================
    // Gestion des statuts — SC-47 (ADMIN/PERSONNEL uniquement)
    // =========================================================================

    @Operation(
        summary = "Changer le statut d'une salle (SC-47)",
        description = """
            Modifie le statut d'une salle en respectant les règles de transition.

            **Transitions autorisées :**
            - DISPONIBLE → EN_MAINTENANCE ✅
            - DISPONIBLE → DESACTIVEE ✅
            - EN_MAINTENANCE → DISPONIBLE ✅
            - EN_MAINTENANCE → DESACTIVEE ✅
            - DESACTIVEE → DISPONIBLE ✅
            - DESACTIVEE → EN_MAINTENANCE ✅
            - OCCUPEE → DISPONIBLE ✅ (fin de réservation)

            **Transitions interdites (RM-ROOM-04/05) :**
            - OCCUPEE → EN_MAINTENANCE ❌ (409)
            - OCCUPEE → DESACTIVEE ❌ (409)
            - DESACTIVEE → OCCUPEE ❌ (409)

            Chaque changement est tracé dans l'historique avec l'auteur et la raison (RM-ROOM-08).

            **Accès :** ADMIN et PERSONNEL uniquement.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Statut mis à jour avec succès — fiche salle retournée"),
        @ApiResponse(responseCode = "400", description = "Données invalides — newStatus est obligatoire"),
        @ApiResponse(responseCode = "401", description = "Non authentifié"),
        @ApiResponse(responseCode = "403", description = "Accès refusé — rôle insuffisant"),
        @ApiResponse(responseCode = "404", description = "Salle introuvable"),
        @ApiResponse(responseCode = "409", description = "Transition de statut interdite (RM-ROOM-04/05)",
                     content = @Content(schema = @Schema(example = "{\"message\":\"Transition de statut interdite : OCCUPEE → EN_MAINTENANCE\"}")))
    })
    @PatchMapping("/{id}/status")
    public ResponseEntity<RoomDetailResponse> changeStatus(
            @Parameter(description = "Identifiant de la salle", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody StatusChangeRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(roomService.changeStatus(id, request, authentication.getName()));
    }

    @Operation(
        summary = "Historique des statuts",
        description = """
            Retourne la liste paginée des changements de statut d'une salle,
            du plus récent au plus ancien.

            Chaque entrée contient : ancien statut, nouveau statut, auteur, raison, date/heure.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Historique retourné — page vide si aucun changement"),
        @ApiResponse(responseCode = "401", description = "Non authentifié"),
        @ApiResponse(responseCode = "404", description = "Salle introuvable")
    })
    @GetMapping("/{id}/status-history")
    public ResponseEntity<Page<StatusHistoryResponse>> getStatusHistory(
            @Parameter(description = "Identifiant de la salle", example = "1")
            @PathVariable Long id,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(roomService.getStatusHistory(id, pageable));
    }

    // =========================================================================
    // Helper
    // =========================================================================

    /**
     * RM-ROOM-06 — Extrait le premier rôle Spring Security de l'authentification.
     * Retourne une chaîne vide si l'authentification est nulle.
     */
    private String extractRole(Authentication authentication) {
        if (authentication == null) return "";
        return authentication.getAuthorities()
                .stream()
                .findFirst()
                .map(a -> a.getAuthority())
                .orElse("");
    }
}
