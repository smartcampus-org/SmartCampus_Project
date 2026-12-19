package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.dto.BulkDecisionRequest;
import com.smartcampus.smartcampus.dto.BulkDecisionResponse;
import com.smartcampus.smartcampus.service.StaffDashboardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sprint 5 — RM-PERS-02 — Validation ou refus groupé des demandes étudiantes (Personnel).
 */
@RestController
@Tag(name = "Réservations", description = "Validation groupée (Sprint 5)")
@SecurityRequirement(name = "bearerAuth")
public class BookingBulkController {

    private final StaffDashboardService service;

    public BookingBulkController(StaffDashboardService service) {
        this.service = service;
    }

    @Operation(summary = "Valider ou refuser plusieurs demandes (Personnel)",
               description = "RM-PERS-02 — Chaque demande est traitée séparément ; la réponse donne le résultat "
                       + "de chacune. 200 même si certaines échouent.")
    @PostMapping("/api/bookings/bulk-decision")
    public ResponseEntity<BulkDecisionResponse> decide(@Valid @RequestBody BulkDecisionRequest request,
                                                       Authentication authentication) {
        return ResponseEntity.ok(service.decide(request, authentication.getName()));
    }
}
