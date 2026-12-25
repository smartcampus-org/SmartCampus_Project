package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.BookingRequest;
import com.smartcampus.smartcampus.dto.BookingResponse;
import com.smartcampus.smartcampus.dto.RejectBookingRequest;
import com.smartcampus.smartcampus.dto.SlotAvailabilityResponse;
import com.smartcampus.smartcampus.dto.WaitlistRequest;
import com.smartcampus.smartcampus.dto.WaitlistResponse;
import com.smartcampus.smartcampus.entity.BookingStatus;
import com.smartcampus.smartcampus.service.BookingService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * SC-123 / SC-124 / SC-125 / SC-126 / SC-127 / SC-128 — Réservations de salles.
 *
 * <ul>
 *   <li>SC-128 : GET  /api/bookings/history             — Historique passé</li>
 *   <li>SC-127 : GET  /api/bookings/check-availability  — Vérifier un créneau</li>
 *   <li>SC-124 : GET  /api/bookings/my                  — Mes réservations</li>
 *   <li>SC-123 : POST /api/bookings                     — Créer une réservation</li>
 *   <li>SC-125 : PUT  /api/bookings/{id}                — Modifier une réservation</li>
 *   <li>SC-126 : PATCH /api/bookings/{id}/cancel        — Annuler une réservation</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/bookings")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Réservations", description = "Création, consultation, modification, annulation, historique et vérification (SC-123 à SC-128)")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    // =========================================================================
    // SC-125 — PUT /api/bookings/{id}
    // =========================================================================

    @Operation(
        summary = "Modifier une réservation EN_ATTENTE future (SC-125)",
        description = """
            Modifie le créneau et/ou le motif d'une réservation **EN_ATTENTE** et **future**.

            **Règles métier :**
            - L'utilisateur doit être le propriétaire → `403` sinon
            - Seules les réservations `EN_ATTENTE` sont modifiables :
              `CONFIRMEE` → `400`, `ANNULEE` → `400`
            - Le créneau actuel doit être futur (startTime > maintenant) → `400` sinon
            - Le nouveau créneau ne doit pas chevaucher une autre réservation active
              sur la même salle (la réservation en cours est exclue de la détection) → `409`
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Réservation mise à jour"),
        @ApiResponse(
            responseCode = "400",
            description = "Modification impossible (réservation passée, CONFIRMEE ou ANNULEE)",
            content = @Content(schema = @Schema(example = "{\"message\":\"Une réservation confirmée ne peut pas être modifiée.\"}"))
        ),
        @ApiResponse(
            responseCode = "403",
            description = "Accès refusé — réservation appartenant à un autre utilisateur",
            content = @Content(schema = @Schema(example = "{\"message\":\"Vous ne pouvez modifier que vos propres réservations.\"}"))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "Réservation introuvable",
            content = @Content(schema = @Schema(example = "{\"message\":\"Réservation introuvable : 42\"}"))
        ),
        @ApiResponse(
            responseCode = "409",
            description = "Conflit de créneau sur la même salle",
            content = @Content(schema = @Schema(example = "{\"message\":\"Ce créneau chevauche une réservation existante.\"}"))
        ),
        @ApiResponse(responseCode = "401", description = "Non authentifié",
                content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}")))
    })
    @PutMapping("/{id}")
    public ResponseEntity<BookingResponse> update(
            @Parameter(description = "Identifiant de la réservation à modifier", required = true)
            @PathVariable Long id,
            @Valid @RequestBody BookingRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(bookingService.update(id, request, authentication.getName()));
    }

    // =========================================================================
    // SC-126 — PATCH /api/bookings/{id}/cancel
    // =========================================================================

    @Operation(
        summary = "Annuler une réservation future (SC-126)",
        description = """
            Annule une réservation **future** de l'utilisateur connecté.

            **Règles métier :**
            - L'utilisateur doit être le propriétaire de la réservation → `403` sinon
            - D4 : une réservation `EN_ATTENTE` ou `CONFIRMEE` s'annule tant que le créneau n'a pas commencé → `400` sinon
            - `ANNULEE`, `REFUSEE`, `EXPIREE` → `400`
            - Le statut passe à `ANNULEE` ; le créneau libéré est proposé à la liste d'attente (D2)
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Réservation annulée — statut ANNULEE"),
        @ApiResponse(
            responseCode = "400",
            description = "Annulation impossible (réservation passée ou déjà annulée)",
            content = @Content(schema = @Schema(example = "{\"message\":\"Impossible d'annuler une réservation dont le créneau a déjà commencé ou est passé.\"}"))
        ),
        @ApiResponse(
            responseCode = "403",
            description = "Accès refusé — réservation appartenant à un autre utilisateur",
            content = @Content(schema = @Schema(example = "{\"message\":\"Vous ne pouvez annuler que vos propres réservations.\"}"))
        ),
        @ApiResponse(
            responseCode = "404",
            description = "Réservation introuvable",
            content = @Content(schema = @Schema(example = "{\"message\":\"Réservation introuvable : 42\"}"))
        ),
        @ApiResponse(responseCode = "401", description = "Non authentifié",
                content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}")))
    })
    @PatchMapping("/{id}/cancel")
    public ResponseEntity<BookingResponse> cancel(
            @Parameter(description = "Identifiant de la réservation à annuler", required = true)
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ResponseEntity.ok(bookingService.cancel(id, authentication.getName()));
    }

    // =========================================================================
    // SC-128 — GET /api/bookings/history
    // =========================================================================

    @Operation(
        summary = "Historique de mes réservations passées (SC-128)",
        description = """
            Retourne les réservations **terminées** de l'utilisateur connecté
            (endTime < maintenant), triées par date décroissante.

            **Filtres optionnels :**
            - `fromDate` — réservations dont le début est ≥ cette date
            - `toDate`   — réservations dont le début est ≤ cette date
            - `roomName` — recherche partielle sur le nom ou le numéro de la salle

            Les réservations ANNULEE sont incluses dans l'historique.
            L'isolation par utilisateur est garantie par le JWT.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Historique retourné avec succès"),
        @ApiResponse(responseCode = "401", description = "Non authentifié",
                content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}")))
    })
    @GetMapping("/history")
    public ResponseEntity<Page<BookingResponse>> getMyHistory(

            @Parameter(description = "Filtre : réservations dont le début est après cette date (ISO 8601)", example = "2026-11-01T00:00:00")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromDate,

            @Parameter(description = "Filtre : réservations dont le début est avant cette date (ISO 8601)", example = "2026-12-31T23:59:59")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toDate,

            @Parameter(description = "Filtre : recherche partielle sur le nom ou le numéro de la salle", example = "A201")
            @RequestParam(required = false) String roomName,

            @ParameterObject
            @PageableDefault(size = 10, sort = "startTime")
            Pageable pageable,

            Authentication authentication
    ) {
        return ResponseEntity.ok(
                bookingService.findMyHistory(
                        authentication.getName(), fromDate, toDate, roomName, pageable));
    }

    // =========================================================================
    // SC-127 — GET /api/bookings/check-availability
    // =========================================================================

    @Operation(
        summary = "Vérifier la disponibilité d'un créneau (SC-127)",
        description = """
            Vérifie si un créneau est libre pour une salle donnée **sans créer de réservation**.

            **Règles SC-127 :**
            - Ignore les réservations `ANNULEE`
            - Détecte les conflits avec `EN_ATTENTE` et `CONFIRMEE`
            - Algorithme : `startTime < fin_existante ET endTime > début_existant`
            - En cas de conflit : `available = false`,
              message = `"Ce créneau chevauche une réservation existante."`
            - Créneau libre : `available = true`
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Résultat de disponibilité"),
        @ApiResponse(responseCode = "400", description = "Paramètres invalides"),
        @ApiResponse(responseCode = "401", description = "Non authentifié",
                content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}")))
    })
    @GetMapping("/check-availability")
    public ResponseEntity<SlotAvailabilityResponse> checkAvailability(
            @Parameter(description = "Identifiant de la salle", required = true)
            @RequestParam @NotNull Long roomId,

            @Parameter(description = "Début du créneau (ISO 8601)", example = "2026-12-20T09:00:00", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,

            @Parameter(description = "Fin du créneau (ISO 8601)", example = "2026-12-20T11:00:00", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime,

            Authentication authentication
    ) {
        String email = authentication != null ? authentication.getName() : null;
        return ResponseEntity.ok(bookingService.checkAvailability(roomId, startTime, endTime, email));
    }

    // =========================================================================
    // SC-123 — POST /api/bookings
    // =========================================================================

    @Operation(
        summary = "Créer une réservation (SC-123)",
        description = """
            Crée une réservation pour l'utilisateur connecté.

            **Règles métier :**
            - La salle doit être `DISPONIBLE` → `400 Bad Request` si `EN_MAINTENANCE` ou `DESACTIVEE`
            - Le créneau ne doit chevaucher aucune réservation active (`EN_ATTENTE` ou `CONFIRMEE`)
              sur la même salle → `409 Conflict`
            - D3 : Étudiant → `EN_ATTENTE` (validation par le Personnel) ; Professeur / Personnel → `CONFIRMEE`
            - D5 : un Étudiant doit demander au moins 4 h avant le début → `400`
            - D7 : l'Administrateur ne réserve pas → `403`
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Réservation créée (EN_ATTENTE ou CONFIRMEE selon le rôle)"),
        @ApiResponse(
            responseCode = "400",
            description = "Salle non disponible (EN_MAINTENANCE ou DESACTIVEE) ou paramètres invalides",
            content = @Content(schema = @Schema(example = "{\"message\":\"La salle A301 ne peut pas être réservée (statut : EN_MAINTENANCE).\"}"))
        ),
        @ApiResponse(
            responseCode = "409",
            description = "Conflit de créneau — salle déjà réservée sur cette plage horaire",
            content = @Content(schema = @Schema(example = "{\"message\":\"Ce créneau chevauche une réservation existante.\"}"))
        ),
        @ApiResponse(
            responseCode = "401",
            description = "Non authentifié",
            content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}"))
        )
    })
    @PostMapping
    public ResponseEntity<BookingResponse> create(
            @Valid @RequestBody BookingRequest request,
            Authentication authentication
    ) {
        BookingResponse response = bookingService.create(request, authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // =========================================================================
    // SC-124 — GET /api/bookings/my
    // =========================================================================

    @Operation(
        summary = "Mes réservations (SC-124)",
        description = """
            Retourne la liste paginée des réservations de l'utilisateur connecté
            (passées et futures), triées par date de début décroissante.

            Filtrage optionnel par statut : `EN_ATTENTE`, `CONFIRMEE`, `ANNULEE`.

            **Isolation stricte :** un utilisateur ne voit jamais les réservations des autres.
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Liste retournée avec succès"),
        @ApiResponse(
            responseCode = "401",
            description = "Non authentifié",
            content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}"))
        )
    })
    @GetMapping("/my")
    public ResponseEntity<Page<BookingResponse>> getMyBookings(

            @Parameter(description = "Filtrer par statut (EN_ATTENTE, CONFIRMEE, ANNULEE). Optionnel.")
            @RequestParam(required = false) BookingStatus status,

            @ParameterObject
            @PageableDefault(size = 10, sort = "startTime")
            Pageable pageable,

            Authentication authentication
    ) {
        String email = authentication.getName();

        Page<BookingResponse> page = (status != null)
                ? bookingService.findMyBookingsByStatus(email, status, pageable)
                : bookingService.findMyBookings(email, pageable);

        return ResponseEntity.ok(page);
    }

    // =========================================================================
    // D3 — Validation par le Personnel
    // =========================================================================

    @Operation(summary = "Demandes en attente de validation (D3 — Personnel)",
               description = "Liste les demandes EN_ATTENTE des étudiants, la plus proche en premier.")
    @GetMapping("/pending")
    public ResponseEntity<Page<BookingResponse>> getPending(
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(bookingService.findPending(pageable));
    }

    @Operation(summary = "Confirmer une demande (D3 — Personnel)",
               description = "EN_ATTENTE → CONFIRMEE. Refusé si la demande a expiré (D5) ou si la salle n'est plus en service.")
    @PatchMapping("/{id}/approve")
    public ResponseEntity<BookingResponse> approve(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(bookingService.approve(id, authentication.getName()));
    }

    @Operation(summary = "Refuser une demande (D3 — Personnel)",
               description = "EN_ATTENTE → REFUSEE, avec un motif obligatoire (400 sinon). Le créneau est proposé à la liste d'attente (D2).")
    @PatchMapping("/{id}/reject")
    public ResponseEntity<BookingResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) RejectBookingRequest request,
            Authentication authentication) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(bookingService.reject(id, authentication.getName(), reason));
    }

    // =========================================================================
    // D2 — Liste d'attente
    // =========================================================================

    @Operation(summary = "S'inscrire sur la liste d'attente d'un créneau pris (D2)",
               description = """
                   Quand le créneau se libère, il est attribué d'abord aux Professeurs et au Personnel,
                   puis aux Étudiants, chacun dans l'ordre d'inscription.
                   - Créneau libre → `400` (réservez directement)
                   - Déjà inscrit ou déjà réservé sur ce créneau → `409`
                   """)
    @PostMapping("/waitlist")
    public ResponseEntity<WaitlistResponse> joinWaitlist(
            @Valid @RequestBody WaitlistRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bookingService.joinWaitlist(request, authentication.getName()));
    }

    @Operation(summary = "Mes inscriptions sur liste d'attente (D2)")
    @GetMapping("/waitlist/my")
    public ResponseEntity<Page<WaitlistResponse>> getMyWaitlist(
            @ParameterObject @PageableDefault(size = 10) Pageable pageable,
            Authentication authentication) {
        return ResponseEntity.ok(bookingService.findMyWaitlist(authentication.getName(), pageable));
    }

    @Operation(summary = "Quitter une liste d'attente (D2)")
    @PatchMapping("/waitlist/{id}/cancel")
    public ResponseEntity<WaitlistResponse> leaveWaitlist(
            @PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(bookingService.leaveWaitlist(id, authentication.getName()));
    }
}
