package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.BookingRequest;
import com.smartcampus.smartcampus.dto.BookingResponse;
import com.smartcampus.smartcampus.dto.SlotAvailabilityResponse;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.*;
import com.smartcampus.smartcampus.repository.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * SC-123 / SC-124 — Logique métier des réservations de salles.
 *
 * <ul>
 *   <li>SC-124 : consultation des réservations de l'utilisateur connecté</li>
 *   <li>SC-123 : création d'une réservation avec règles métier strictes</li>
 *   <li>SC-123 : scheduler toutes les minutes pour DISPONIBLE → OCCUPEE et retour</li>
 * </ul>
 */
@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepository          bookingRepository;
    private final RoomRepository             roomRepository;
    private final UserRepository             userRepository;
    private final RoomStatusHistoryRepository historyRepository;
    private final AuditService               auditService;

    public BookingService(
            BookingRepository bookingRepository,
            RoomRepository roomRepository,
            UserRepository userRepository,
            RoomStatusHistoryRepository historyRepository,
            AuditService auditService
    ) {
        this.bookingRepository  = bookingRepository;
        this.roomRepository     = roomRepository;
        this.userRepository     = userRepository;
        this.historyRepository  = historyRepository;
        this.auditService       = auditService;
    }

    // =========================================================================
    // SC-125 — Modification d'une réservation future EN_ATTENTE
    // =========================================================================

    /**
     * Modifie le créneau et/ou le motif d'une réservation EN_ATTENTE future.
     *
     * <p>Règles appliquées dans l'ordre :
     * <ol>
     *   <li>La réservation doit exister (404)</li>
     *   <li>L'utilisateur doit en être le propriétaire (403)</li>
     *   <li>Seul le statut EN_ATTENTE est modifiable — CONFIRMEE et ANNULEE refusés (400)</li>
     *   <li>Le créneau actuel doit être futur — startTime &gt; now (400)</li>
     *   <li>Cohérence temporelle du nouveau créneau : startTime avant endTime</li>
     *   <li>Aucun conflit avec une autre réservation active sur la même salle,
     *       en excluant la réservation courante (409)</li>
     *   <li>Mise à jour des champs startTime, endTime, reason</li>
     * </ol>
     *
     * @param bookingId identifiant de la réservation à modifier
     * @param request   nouveau créneau et motif
     * @param email     email de l'utilisateur connecté (extrait du JWT)
     * @return réservation mise à jour
     */
    @Transactional
    public BookingResponse update(Long bookingId, BookingRequest request, String email) {

        // 1. Réservation existante
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));

        // 2. Propriétaire uniquement
        if (!booking.getUser().getEmail().equals(email)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Vous ne pouvez modifier que vos propres réservations.");
        }

        // 3. Seul EN_ATTENTE est modifiable
        if (booking.getStatus() == BookingStatus.CONFIRMEE) {
            throw new BookingModificationNotAllowedException(
                    "Une réservation confirmée ne peut pas être modifiée.");
        }
        if (booking.getStatus() == BookingStatus.ANNULEE) {
            throw new BookingModificationNotAllowedException(
                    "Une réservation annulée ne peut pas être modifiée.");
        }

        // 4. Créneau actuel doit être futur
        LocalDateTime now = LocalDateTime.now();
        if (!booking.getStartTime().isAfter(now)) {
            throw new BookingModificationNotAllowedException(
                    "Impossible de modifier une réservation dont le créneau a déjà commencé ou est passé.");
        }

        // 5. Cohérence temporelle du nouveau créneau
        if (!request.startTime().isBefore(request.endTime())) {
            throw new IllegalArgumentException(
                    "La date de début doit être antérieure à la date de fin.");
        }

        // 6. Détection de conflit — SC-127 — en excluant la réservation courante
        Room room = booking.getRoom();
        boolean conflict = bookingRepository.existsConflict(
                room.getId(), request.startTime(), request.endTime(), bookingId);
        if (conflict) {
            throw new BookingConflictException();
        }

        // 7. Mise à jour
        booking.setStartTime(request.startTime());
        booking.setEndTime(request.endTime());
        booking.setReason(request.reason());
        bookingRepository.save(booking);

        auditService.log("BOOKING_UPDATED", email,
                "Réservation #" + bookingId + " modifiée — salle " + room.getRoomNumber()
                        + " du " + request.startTime() + " au " + request.endTime(),
                AuditLog.SUCCESS);

        return toResponse(booking);
    }

    // =========================================================================
    // SC-126 — Annulation d'une réservation future
    // =========================================================================

    /**
     * Annule une réservation future appartenant à l'utilisateur connecté.
     *
     * <p>Règles appliquées dans l'ordre :
     * <ol>
     *   <li>La réservation doit exister (404 sinon)</li>
     *   <li>L'utilisateur doit en être le propriétaire (403 sinon)</li>
     *   <li>La réservation ne doit pas être déjà annulée (400)</li>
     *   <li>Le créneau doit être futur — startTime &gt; now (400 sinon)</li>
     *   <li>Statut → ANNULEE</li>
     *   <li>Si la salle était OCCUPEE à cause de cette réservation (CONFIRMEE en cours),
     *       elle repasse à DISPONIBLE</li>
     * </ol>
     *
     * @param bookingId identifiant de la réservation à annuler
     * @param email     email de l'utilisateur connecté (extrait du JWT)
     * @return réservation mise à jour avec statut ANNULEE
     */
    @Transactional
    public BookingResponse cancel(Long bookingId, String email) {

        // 1. Réservation existante
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));

        // 2. Propriétaire uniquement
        if (!booking.getUser().getEmail().equals(email)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Vous ne pouvez annuler que vos propres réservations.");
        }

        // 3. Déjà annulée
        if (booking.getStatus() == BookingStatus.ANNULEE) {
            throw new BookingCancellationNotAllowedException(
                    "Cette réservation est déjà annulée.");
        }

        // 4. Réservation passée — startTime doit être dans le futur
        LocalDateTime now = LocalDateTime.now();
        if (!booking.getStartTime().isAfter(now)) {
            throw new BookingCancellationNotAllowedException(
                    "Impossible d'annuler une réservation dont le créneau a déjà commencé ou est passé.");
        }

        // 5. Passage à ANNULEE
        booking.setStatus(BookingStatus.ANNULEE);
        bookingRepository.save(booking);

        // 6. Libération de la salle si elle était OCCUPEE par cette réservation
        // (cas CONFIRMEE qui aurait déjà déclenché le scheduler)
        Room room = booking.getRoom();
        if (room.getStatus() == RoomStatus.OCCUPEE) {
            recordStatusChange(room, RoomStatus.DISPONIBLE,
                    "Annulation réservation #" + bookingId, email);
            room.setStatus(RoomStatus.DISPONIBLE);
            roomRepository.save(room);
            log.info("[SC-126] Salle {} libérée suite à annulation réservation #{}",
                    room.getRoomNumber(), bookingId);
        }

        auditService.log("BOOKING_CANCELLED", email,
                "Réservation #" + bookingId + " annulée — salle " + room.getRoomNumber(),
                AuditLog.SUCCESS);

        return toResponse(booking);
    }

    // =========================================================================
    // SC-128 — Historique des réservations passées
    // =========================================================================

    /**
     * Retourne les réservations passées (endTime &lt; maintenant) de l'utilisateur,
     * filtrables par date de début (fromDate, toDate) et par nom/numéro de salle.
     * Triées par date décroissante (les plus récentes en premier).
     *
     * @param email    email extrait du principal JWT
     * @param fromDate début de la plage de filtrage (optionnel)
     * @param toDate   fin de la plage de filtrage (optionnel)
     * @param roomName recherche partielle sur nom ou numéro de salle (optionnel)
     * @param pageable pagination
     */
    @Transactional(readOnly = true)
    public Page<BookingResponse> findMyHistory(
            String email,
            LocalDateTime fromDate,
            LocalDateTime toDate,
            String roomName,
            Pageable pageable) {

        // toDate : on inclut toute la journée de fin → on pousse à 23:59:59 si besoin
        LocalDateTime now = LocalDateTime.now();
        String roomFilter = (roomName != null && !roomName.isBlank()) ? roomName.trim() : null;

        return bookingRepository
                .findHistoryByUser(email, now, fromDate, toDate, roomFilter, pageable)
                .map(this::toResponse);
    }

    // =========================================================================
    // SC-124 — Consultation "Mes réservations"
    // =========================================================================

    @Transactional(readOnly = true)
    public Page<BookingResponse> findMyBookings(String email, Pageable pageable) {
        return bookingRepository
                .findByUserEmail(email, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<BookingResponse> findMyBookingsByStatus(
            String email, BookingStatus status, Pageable pageable) {
        return bookingRepository
                .findByUserEmailAndStatus(email, status, pageable)
                .map(this::toResponse);
    }

    // =========================================================================
    // SC-127 — Vérification de disponibilité d'un créneau (sans créer)
    // =========================================================================

    /**
     * Vérifie si un créneau est disponible pour une salle donnée sans créer
     * de réservation. Utilisé par le frontend pour un retour en temps réel.
     * <p>
     * Règles SC-127 : ignore ANNULEE, vérifie EN_ATTENTE et CONFIRMEE.
     *
     * @param roomId    identifiant de la salle
     * @param startTime début du créneau
     * @param endTime   fin du créneau
     * @return résultat de disponibilité avec message
     */
    @Transactional(readOnly = true)
    public SlotAvailabilityResponse checkAvailability(
            Long roomId, LocalDateTime startTime, LocalDateTime endTime) {

        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RoomNotFoundException(roomId));

        // Salle non réservable structurellement
        if (room.getStatus() == RoomStatus.EN_MAINTENANCE
                || room.getStatus() == RoomStatus.DESACTIVEE) {
            return new SlotAvailabilityResponse(
                    false, roomId, startTime, endTime,
                    "La salle « " + room.getRoomNumber()
                            + " » n'est pas disponible (statut : " + room.getStatus() + ").");
        }

        boolean conflict = bookingRepository.existsConflict(roomId, startTime, endTime, null);

        return new SlotAvailabilityResponse(
                !conflict,
                roomId,
                startTime,
                endTime,
                conflict
                        ? "Ce créneau chevauche une réservation existante."
                        : "Ce créneau est disponible.");
    }

    // =========================================================================
    // SC-123 — Création d'une réservation
    // =========================================================================

    /**
     * Crée une réservation pour l'utilisateur connecté.
     *
     * <p>Règles appliquées dans l'ordre :
     * <ol>
     *   <li>Validation temporelle : startTime avant endTime</li>
     *   <li>La salle doit être DISPONIBLE (400 sinon)</li>
     *   <li>Aucune réservation active (EN_ATTENTE ou CONFIRMEE) ne chevauche le créneau (409 sinon)</li>
     *   <li>Création avec statut EN_ATTENTE</li>
     * </ol>
     *
     * @param request données de la réservation
     * @param email   email extrait du principal JWT
     * @return réservation créée
     */
    @Transactional
    public BookingResponse create(BookingRequest request, String email) {

        // 1. Cohérence temporelle
        if (!request.startTime().isBefore(request.endTime())) {
            throw new IllegalArgumentException(
                    "La date de début doit être antérieure à la date de fin.");
        }

        // 2. Salle existante et DISPONIBLE
        Room room = roomRepository.findById(request.roomId())
                .orElseThrow(() -> new RoomNotFoundException(request.roomId()));

        if (room.getStatus() == RoomStatus.EN_MAINTENANCE
                || room.getStatus() == RoomStatus.DESACTIVEE) {
            throw new RoomNotAvailableException(room.getRoomNumber(), room.getStatus().name());
        }

        // 3. Détection de conflit de créneau — SC-127
        // Ignore les réservations ANNULEE, vérifie EN_ATTENTE et CONFIRMEE uniquement.
        // Message imposé par SC-127 : "Ce créneau chevauche une réservation existante."
        boolean conflict = bookingRepository.existsConflict(
                room.getId(), request.startTime(), request.endTime(), null);
        if (conflict) {
            throw new BookingConflictException();
        }

        // 4. Utilisateur connecté
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException(email));

        // 5. Création avec statut EN_ATTENTE
        Booking booking = new Booking();
        booking.setUser(user);
        booking.setRoom(room);
        booking.setStartTime(request.startTime());
        booking.setEndTime(request.endTime());
        booking.setReason(request.reason());
        booking.setStatus(BookingStatus.EN_ATTENTE);

        Booking saved = bookingRepository.save(booking);

        auditService.log("BOOKING_CREATED", email,
                "Réservation créée pour salle " + room.getRoomNumber()
                        + " du " + request.startTime() + " au " + request.endTime(),
                AuditLog.SUCCESS);

        return toResponse(saved);
    }

    // =========================================================================
    // SC-123 — Scheduler : DISPONIBLE → OCCUPEE et OCCUPEE → DISPONIBLE
    // =========================================================================

    /**
     * Toutes les minutes : passe les salles en OCCUPEE lorsque le créneau d'une
     * réservation CONFIRMEE commence, et les libère quand il se termine.
     *
     * <p>Une réservation EN_ATTENTE ne déclenche <strong>pas</strong> le passage
     * en OCCUPEE ; seules les CONFIRMEE le font.
     */
    @Scheduled(fixedRate = 60_000)
    @Transactional
    public void syncRoomStatuses() {
        LocalDateTime now = LocalDateTime.now();

        // — Début de créneau : DISPONIBLE → OCCUPEE
        List<Booking> starting = bookingRepository.findActiveConfirmedBookings(now);
        for (Booking b : starting) {
            Room room = b.getRoom();
            if (room.getStatus() != RoomStatus.OCCUPEE) {
                recordStatusChange(room, RoomStatus.OCCUPEE,
                        "Réservation #" + b.getId() + " en cours",
                        "scheduler");
                room.setStatus(RoomStatus.OCCUPEE);
                roomRepository.save(room);
                log.info("[SCHEDULER] Salle {} passée en OCCUPEE (réservation #{})",
                        room.getRoomNumber(), b.getId());
            }
        }

        // — Fin de créneau : OCCUPEE → DISPONIBLE
        List<Booking> finished = bookingRepository.findFinishedBookings(now);
        for (Booking b : finished) {
            Room room = b.getRoom();
            recordStatusChange(room, RoomStatus.DISPONIBLE,
                    "Fin réservation #" + b.getId(),
                    "scheduler");
            room.setStatus(RoomStatus.DISPONIBLE);
            roomRepository.save(room);
            log.info("[SCHEDULER] Salle {} libérée (réservation #{} terminée)",
                    room.getRoomNumber(), b.getId());
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void recordStatusChange(Room room, RoomStatus newStatus,
                                    String reason, String changedBy) {
        RoomStatusHistory h = new RoomStatusHistory();
        h.setRoom(room);
        h.setOldStatus(room.getStatus());
        h.setNewStatus(newStatus);
        h.setChangedBy(changedBy);
        h.setReason(reason);
        historyRepository.save(h);
    }

    private BookingResponse toResponse(Booking b) {
        return new BookingResponse(
                b.getId(),
                b.getRoom().getName() != null
                        ? b.getRoom().getName()
                        : b.getRoom().getRoomNumber(),
                b.getRoom().getRoomNumber(),
                b.getRoom().getBuilding().getName(),
                b.getStartTime(),
                b.getEndTime(),
                b.getStatus(),
                b.getReason(),
                b.getCreatedAt()
        );
    }
}
