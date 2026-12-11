package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.BookingRequest;
import com.smartcampus.smartcampus.dto.BookingResponse;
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

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * SC-123 / SC-124 — Réservations de salles.
 *
 * <ul>
 *   <li>SC-124 : GET  /api/bookings/my          — Mes réservations (paginées, filtrables)</li>
 *   <li>SC-123 : POST /api/bookings              — Créer une réservation</li>
 * </ul>
 *
 * Toutes les routes nécessitent un token JWT valide.
 */
@RestController
@RequestMapping("/api/bookings")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Réservations", description = "Création et consultation des réservations (SC-123 / SC-124)")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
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
            - La réservation est créée avec le statut `EN_ATTENTE`
            - Lorsque le créneau commence, la salle passe automatiquement en `OCCUPEE`
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Réservation créée avec statut EN_ATTENTE"),
        @ApiResponse(
            responseCode = "400",
            description = "Salle non disponible (EN_MAINTENANCE ou DESACTIVEE) ou paramètres invalides",
            content = @Content(schema = @Schema(example = "{\"message\":\"La salle A301 ne peut pas être réservée (statut : EN_MAINTENANCE).\"}"))
        ),
        @ApiResponse(
            responseCode = "409",
            description = "Conflit de créneau — salle déjà réservée sur cette plage horaire",
            content = @Content(schema = @Schema(example = "{\"message\":\"La salle A201 est déjà réservée sur ce créneau.\"}"))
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
}
