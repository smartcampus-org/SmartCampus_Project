package com.smartcampus.smartcampus.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

// BACKEND 3/4/5 — Exceptions métier des salles

@RestControllerAdvice
public class GlobalExceptionHandler {

    // SC-8 / SC-101 — Identifiants incorrects (message générique)
    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(
            InvalidCredentialsException ex) {

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-13 — Compte verrouillé
    @ExceptionHandler(AccountLockedException.class)
    public ResponseEntity<Map<String, String>> handleAccountLocked(
            AccountLockedException ex) {

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", ex.getMessage()));
    }

    // RM-AUTH-02 — Domaine email non institutionnel
    @ExceptionHandler(InvalidEmailDomainException.class)
    public ResponseEntity<Map<String, String>> handleInvalidEmailDomain(
            InvalidEmailDomainException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-86 — E-mail déjà utilisé
    @ExceptionHandler(EmailAlreadyUsedException.class)
    public ResponseEntity<Map<String, String>> handleEmailAlreadyUsed(
            EmailAlreadyUsedException ex) {

        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-87 — Rôle introuvable
    @ExceptionHandler(RoleNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleRoleNotFound(
            RoleNotFoundException ex) {

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage()));
    }

    // Sprint 5 — D6 : adresse Admin non confirmée (mot de passe correct)
    @ExceptionHandler(EmailNotVerifiedException.class)
    public ResponseEntity<Map<String, Object>> handleEmailNotVerified(EmailNotVerifiedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("message", ex.getMessage(), "emailVerificationRequired", true));
    }

    // SC-88 — Token invalide ou expiré
    @ExceptionHandler(InvalidOrExpiredTokenException.class)
    public ResponseEntity<Map<String, String>> handleInvalidToken(
            InvalidOrExpiredTokenException ex) {

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-90 — Utilisateur introuvable
    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleUserNotFound(
            UserNotFoundException ex) {

        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("message", ex.getMessage()));
    }

    // BACKEND 1/3 — Bâtiment introuvable
    @ExceptionHandler(BuildingNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleBuildingNotFound(
            BuildingNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("message", ex.getMessage()));
    }

    // BACKEND 1/3 — Nom de bâtiment déjà utilisé
    @ExceptionHandler(BuildingNameAlreadyExistsException.class)
    public ResponseEntity<Map<String, String>> handleBuildingNameExists(
            BuildingNameAlreadyExistsException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    // BACKEND 2/3 — Salle introuvable
    @ExceptionHandler(RoomNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleRoomNotFound(
            RoomNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("message", ex.getMessage()));
    }

    // BACKEND 3 — Numéro de salle déjà utilisé dans le bâtiment
    @ExceptionHandler(RoomNumberAlreadyExistsException.class)
    public ResponseEntity<Map<String, String>> handleRoomNumberExists(
            RoomNumberAlreadyExistsException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    // BACKEND 4 — Équipement introuvable
    @ExceptionHandler(EquipmentNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleEquipmentNotFound(
            EquipmentNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("message", ex.getMessage()));
    }

    // RM-ROOM-04/05 — Transition de statut interdite
    @ExceptionHandler(InvalidStatusTransitionException.class)
    public ResponseEntity<Map<String, String>> handleInvalidTransition(
            InvalidStatusTransitionException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-124 — Réservation introuvable
    @ExceptionHandler(BookingNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleBookingNotFound(
            BookingNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-123 — Salle non disponible pour réservation (EN_MAINTENANCE / DESACTIVEE)
    @ExceptionHandler(RoomNotAvailableException.class)
    public ResponseEntity<Map<String, String>> handleRoomNotAvailable(
            RoomNotAvailableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-123 — Conflit de créneau (réservation qui se chevauche)
    @ExceptionHandler(BookingConflictException.class)
    public ResponseEntity<Map<String, String>> handleBookingConflict(
            BookingConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-126 — Annulation impossible (réservation passée ou déjà annulée)
    @ExceptionHandler(BookingCancellationNotAllowedException.class)
    public ResponseEntity<Map<String, String>> handleCancellationNotAllowed(
            BookingCancellationNotAllowedException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-125 — Modification impossible (réservation passée, CONFIRMEE ou ANNULEE)
    @ExceptionHandler(BookingModificationNotAllowedException.class)
    public ResponseEntity<Map<String, String>> handleModificationNotAllowed(
            BookingModificationNotAllowedException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage()));
    }

    // SC-126 — Accès refusé (réservation d'un autre utilisateur)
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(
            org.springframework.security.access.AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("message", ex.getMessage()));
    }

    // D2 / D3 / D5 — Règle de réservation non respectée (délai, statut, liste d'attente)
    @ExceptionHandler(BookingRuleException.class)
    public ResponseEntity<Map<String, String>> handleBookingRule(BookingRuleException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage()));
    }

    // D2 — Inscription en double sur la liste d'attente
    @ExceptionHandler(WaitlistConflictException.class)
    public ResponseEntity<Map<String, String>> handleWaitlistConflict(WaitlistConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    // D1 / RG-PERS-05 — Salle avec réservation en cours ou réservations futures
    @ExceptionHandler(RoomHasBookingsException.class)
    public ResponseEntity<Map<String, Object>> handleRoomHasBookings(RoomHasBookingsException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage(),
                             "futureBookings", ex.getFutureBookings(),
                             "confirmationRequired", ex.getFutureBookings() > 0));
    }

    // Sprint 4 — ADMIN — Action interdite (son propre rôle, dernier Admin…)
    @ExceptionHandler(AdminActionNotAllowedException.class)
    public ResponseEntity<Map<String, String>> handleAdminActionNotAllowed(AdminActionNotAllowedException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    // Sprint 4 — SIGNAL — Doublon ou transition interdite
    @ExceptionHandler(ReportConflictException.class)
    public ResponseEntity<Map<String, String>> handleReportConflict(ReportConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", ex.getMessage()));
    }

    // Sprint 4 — SIGNAL / NOTIF — Ressource introuvable
    @ExceptionHandler({ReportNotFoundException.class, NotificationNotFoundException.class})
    public ResponseEntity<Map<String, String>> handleSprint4NotFound(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("message", ex.getMessage()));
    }

    // RG-SEC-03 — Paramètre invalide : 400 au lieu de 500
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", ex.getMessage() != null ? ex.getMessage() : "Requête invalide"));
    }

    // Validation des champs (@Valid)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationErrors(
            MethodArgumentNotValidException ex) {

        Map<String, String> errors = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.put(error.getField(), error.getDefaultMessage());
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errors);
    }
}
