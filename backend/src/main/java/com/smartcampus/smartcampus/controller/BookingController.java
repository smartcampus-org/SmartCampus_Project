package com.smartcampus.smartcampus.controller;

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

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * SC-124 — Consultation des réservations de l'utilisateur connecté.
 * <p>
 * Toutes les routes de ce controller nécessitent un token JWT valide.
 * Les données retournées sont toujours limitées à l'utilisateur authentifié.
 */
@RestController
@RequestMapping("/api/bookings")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Réservations", description = "Consultation des réservations de l'utilisateur connecté (SC-124)")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    // =========================================================================
    // SC-124 — GET /api/bookings/my
    // =========================================================================

    @Operation(
        summary = "Mes réservations (SC-124)",
        description = """
            Retourne la liste paginée des réservations de l'utilisateur connecté
            (passées et futures), triées par date de début décroissante.

            **Filtrage optionnel par statut :**
            - `EN_ATTENTE`  — demande soumise, en attente de validation
            - `CONFIRMEE`   — réservation acceptée
            - `ANNULEE`     — réservation annulée

            Sans paramètre `status`, toutes les réservations sont retournées.

            **Isolation stricte :** un utilisateur ne peut jamais accéder
            aux réservations des autres (filtre automatique par JWT).
            """
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Liste retournée avec succès"),
        @ApiResponse(
            responseCode = "401",
            description = "Non authentifié — token JWT absent ou invalide",
            content = @Content(schema = @Schema(example = "{\"message\":\"Unauthorized\"}"))
        )
    })
    @GetMapping("/my")
    public ResponseEntity<Page<BookingResponse>> getMyBookings(

            @Parameter(
                description = "Filtrer par statut (EN_ATTENTE, CONFIRMEE, ANNULEE). " +
                              "Optionnel — toutes les réservations si absent.",
                example = "CONFIRMEE"
            )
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
