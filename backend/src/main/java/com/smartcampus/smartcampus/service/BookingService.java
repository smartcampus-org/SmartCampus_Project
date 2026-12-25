package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.config.BookingRules;
import com.smartcampus.smartcampus.dto.BookingRequest;
import com.smartcampus.smartcampus.dto.BookingResponse;
import com.smartcampus.smartcampus.dto.SlotAvailabilityResponse;
import com.smartcampus.smartcampus.dto.WaitlistRequest;
import com.smartcampus.smartcampus.dto.WaitlistResponse;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.*;
import com.smartcampus.smartcampus.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * SC-123 à SC-128 — Logique métier des réservations, avec les décisions validées :
 *
 * <ul>
 *   <li><b>D1</b> : aucune réservation ne modifie le statut enregistré d'une salle ;
 *       l'occupation est calculée (plus de planificateur DISPONIBLE ↔ OCCUPEE).</li>
 *   <li><b>D2</b> : liste d'attente par créneau ; à la libération, priorité aux Professeurs
 *       (et au Personnel), puis aux Étudiants, chacun dans l'ordre d'inscription.</li>
 *   <li><b>D3</b> : une demande d'Étudiant est EN_ATTENTE et validée ou refusée par le Personnel ;
 *       les réservations des Professeurs et du Personnel sont CONFIRMEE directement.</li>
 *   <li><b>D4</b> : annulation possible (EN_ATTENTE ou CONFIRMEE) tant que le créneau n'a pas commencé ;
 *       une réservation CONFIRMEE ne se modifie pas.</li>
 *   <li><b>D5</b> : une demande EN_ATTENTE expire 24 h après sa création ou 2 h avant le début
 *       (le plus tôt des deux) ; un Étudiant doit demander au moins 4 h avant le début.</li>
 *   <li><b>D7</b> : l'Administrateur ne réserve pas.</li>
 *   <li><b>D10</b> : une salle EN_MAINTENANCE ou DESACTIVEE n'est pas réservable.</li>
 * </ul>
 */
@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    static final String ROLE_ETUDIANT   = "ETUDIANT";
    static final String ROLE_PROFESSEUR = "PROFESSEUR";
    static final String ROLE_PERSONNEL  = "PERSONNEL";
    static final String ROLE_ADMIN      = "ADMIN";

    private final BookingRepository  bookingRepository;
    private final RoomRepository     roomRepository;
    private final UserRepository     userRepository;
    private final WaitlistRepository waitlistRepository;
    private final AuditService       auditService;
    private final NotificationService notificationService;
    private final BookingRules       rules;

    public BookingService(
            BookingRepository bookingRepository,
            RoomRepository roomRepository,
            UserRepository userRepository,
            WaitlistRepository waitlistRepository,
            AuditService auditService,
            NotificationService notificationService,
            BookingRules rules
    ) {
        this.bookingRepository  = bookingRepository;
        this.roomRepository     = roomRepository;
        this.userRepository     = userRepository;
        this.waitlistRepository = waitlistRepository;
        this.auditService       = auditService;
        this.notificationService = notificationService;
        this.rules              = rules;
    }

    // =========================================================================
    // SC-123 / D3 / D5 — Création
    // =========================================================================

    /**
     * Crée une réservation pour l'utilisateur connecté.
     * <ol>
     *   <li>Début avant fin</li>
     *   <li>D7 : l'Administrateur ne réserve pas (403)</li>
     *   <li>Salle visible (D10 : DESACTIVEE → 404 pour Étudiant/Professeur) et en service (400)</li>
     *   <li>D5 : un Étudiant demande au moins 4 h avant le début (400)</li>
     *   <li>Aucun chevauchement avec une réservation EN_ATTENTE ou CONFIRMEE (409), sauf priorité
     *       enseignant : un Professeur ou le Personnel prend la place des demandes étudiantes
     *       encore EN_ATTENTE, qui sont refusées automatiquement</li>
     *   <li>D3 : Étudiant → EN_ATTENTE ; Professeur / Personnel → CONFIRMEE</li>
     * </ol>
     */
    @Transactional
    public BookingResponse create(BookingRequest request, String email) {
        validateSlot(request.startTime(), request.endTime());

        User user = getUser(email);
        String role = roleOf(user);
        ensureCanBook(role);

        Room room = getBookableRoom(request.roomId(), role);
        LocalDateTime now = LocalDateTime.now();
        ensureStudentNotice(role, request.startTime(), now);
        ensureMaxDuration(role, request.startTime(), request.endTime());
        ensureQuotas(user, role, now);

        claimSlot(room.getId(), request.startTime(), request.endTime(), role, email, now);

        Booking booking = new Booking();
        booking.setUser(user);
        booking.setRoom(room);
        booking.setStartTime(request.startTime());
        booking.setEndTime(request.endTime());
        booking.setReason(request.reason());
        booking.setCreatedAt(now);
        booking.setStatus(isStudent(role) ? BookingStatus.EN_ATTENTE : BookingStatus.CONFIRMEE);
        if (booking.getStatus() == BookingStatus.CONFIRMEE) {
            booking.setDecidedAt(now);
        }

        Booking saved = bookingRepository.save(booking);

        auditService.log("BOOKING_CREATED", email,
                "Réservation #" + saved.getId() + " (" + saved.getStatus() + ") salle " + room.getRoomNumber()
                        + " du " + request.startTime() + " au " + request.endTime(),
                AuditLog.SUCCESS);

        notifyCreated(saved);
        return toResponse(saved);
    }

    // =========================================================================
    // SC-125 / D4 — Modification d'une demande EN_ATTENTE future
    // =========================================================================

    /**
     * Modifie le créneau et/ou le motif d'une demande EN_ATTENTE qui n'a pas commencé.
     * D4 : une réservation CONFIRMEE ne se modifie pas (il faut l'annuler et refaire une demande).
     * Toutes les règles de création sont revérifiées. La salle ne peut pas être changée.
     */
    @Transactional
    public BookingResponse update(Long bookingId, BookingRequest request, String email) {
        Booking booking = getOwnedBooking(bookingId, email, "modifier");

        if (booking.getStatus() != BookingStatus.EN_ATTENTE) {
            throw new BookingModificationNotAllowedException(switch (booking.getStatus()) {
                case CONFIRMEE -> "Une réservation confirmée ne peut pas être modifiée. "
                        + "Annulez-la puis faites une nouvelle demande.";
                case ANNULEE   -> "Une réservation annulée ne peut pas être modifiée.";
                case REFUSEE   -> "Une réservation refusée ne peut pas être modifiée.";
                case EXPIREE   -> "Une demande expirée ne peut pas être modifiée.";
                default        -> "Cette réservation ne peut pas être modifiée.";
            });
        }

        LocalDateTime now = LocalDateTime.now();
        if (!booking.getStartTime().isAfter(now)) {
            throw new BookingModificationNotAllowedException(
                    "Impossible de modifier une réservation dont le créneau a déjà commencé ou est passé.");
        }

        if (request.roomId() != null && !request.roomId().equals(booking.getRoom().getId())) {
            throw new BookingRuleException(
                    "La salle d'une réservation ne peut pas être changée. Annulez-la et faites une nouvelle demande.");
        }

        validateSlot(request.startTime(), request.endTime());
        String role = roleOf(booking.getUser());
        Room room = getBookableRoom(booking.getRoom().getId(), role);
        ensureStudentNotice(role, request.startTime(), now);
        ensureMaxDuration(role, request.startTime(), request.endTime());

        if (bookingRepository.existsConflict(room.getId(), request.startTime(), request.endTime(), bookingId)) {
            throw new BookingConflictException();
        }

        LocalDateTime oldStart = booking.getStartTime();
        LocalDateTime oldEnd   = booking.getEndTime();

        booking.setStartTime(request.startTime());
        booking.setEndTime(request.endTime());
        booking.setReason(request.reason());
        bookingRepository.save(booking);

        auditService.log("BOOKING_UPDATED", email,
                "Réservation #" + bookingId + " modifiée — salle " + room.getRoomNumber()
                        + " du " + request.startTime() + " au " + request.endTime(),
                AuditLog.SUCCESS);

        // L'ancien créneau peut s'être (en partie) libéré
        promoteWaitlist(room, oldStart, oldEnd);

        return toResponse(booking);
    }

    // =========================================================================
    // SC-126 / D4 — Annulation par l'auteur
    // =========================================================================

    /**
     * D4 — Annule une réservation EN_ATTENTE ou CONFIRMEE qui n'a pas commencé.
     * Le créneau libéré est proposé à la liste d'attente (D2).
     */
    @Transactional
    public BookingResponse cancel(Long bookingId, String email) {
        Booking booking = getOwnedBooking(bookingId, email, "annuler");

        if (!booking.getStatus().blocksSlot()) {
            throw new BookingCancellationNotAllowedException(switch (booking.getStatus()) {
                case ANNULEE -> "Cette réservation est déjà annulée.";
                case REFUSEE -> "Cette réservation a été refusée : il n'y a rien à annuler.";
                case EXPIREE -> "Cette demande a expiré : il n'y a rien à annuler.";
                default      -> "Cette réservation ne peut pas être annulée.";
            });
        }

        if (!booking.getStartTime().isAfter(LocalDateTime.now())) {
            throw new BookingCancellationNotAllowedException(
                    "Impossible d'annuler une réservation dont le créneau a déjà commencé ou est passé.");
        }

        booking.setStatus(BookingStatus.ANNULEE);
        bookingRepository.save(booking);

        auditService.log("BOOKING_CANCELLED", email,
                "Réservation #" + bookingId + " annulée — salle " + booking.getRoom().getRoomNumber(),
                AuditLog.SUCCESS);

        promoteWaitlist(booking.getRoom(), booking.getStartTime(), booking.getEndTime());
        return toResponse(booking);
    }

    // =========================================================================
    // D3 — Validation et refus par le Personnel
    // =========================================================================

    /** Sprint 5 — Tableau de bord du Personnel : réservations EN_ATTENTE ou CONFIRMEE qui chevauchent la période. */
    @Transactional(readOnly = true)
    public List<BookingResponse> findScheduleBetween(LocalDateTime from, LocalDateTime to) {
        return bookingRepository.findOverlapping(
                        java.util.EnumSet.of(BookingStatus.EN_ATTENTE, BookingStatus.CONFIRMEE), from, to)
                .stream().map(this::toResponse).toList();
    }

    /** D3 — Demandes EN_ATTENTE à traiter, la plus proche en premier. */
    @Transactional(readOnly = true)
    public Page<BookingResponse> findPending(Pageable pageable) {
        return bookingRepository.findPending(pageable).map(this::toResponse);
    }

    /**
     * D3 — Le Personnel confirme une demande EN_ATTENTE.
     * Refusé si la demande n'est plus en attente, si elle a expiré (D5) ou si la salle
     * n'est plus en service.
     */
    @Transactional
    public BookingResponse approve(Long bookingId, String staffEmail) {
        Booking booking = getPendingForDecision(bookingId);
        Room room = booking.getRoom();
        if (room.getStatus() != RoomStatus.DISPONIBLE && room.getStatus() != RoomStatus.OCCUPEE) {
            throw new RoomNotAvailableException(room.getRoomNumber(), room.getStatus().name());
        }

        booking.setStatus(BookingStatus.CONFIRMEE);
        booking.setDecidedBy(staffEmail);
        booking.setDecidedAt(LocalDateTime.now());
        bookingRepository.save(booking);

        auditService.log("BOOKING_APPROVED", staffEmail,
                "Réservation #" + bookingId + " confirmée — salle " + room.getRoomNumber(),
                AuditLog.SUCCESS, "status=EN_ATTENTE", "status=CONFIRMEE");

        notify(booking.getUser(), NotificationType.BOOKING_CONFIRMED, "Votre réservation est confirmée",
                "Votre demande pour la salle " + describe(booking) + " a été confirmée.");
        return toResponse(booking);
    }

    /**
     * D3 / RM-BOOK-02 — Le Personnel refuse une demande EN_ATTENTE, avec un motif obligatoire ;
     * le créneau est proposé à la liste d'attente.
     */
    @Transactional
    public BookingResponse reject(Long bookingId, String staffEmail, String reason) {
        ensureRejectReason(reason);
        Booking booking = getPendingForDecision(bookingId);

        booking.setStatus(BookingStatus.REFUSEE);
        booking.setDecidedBy(staffEmail);
        booking.setDecidedAt(LocalDateTime.now());
        booking.setDecisionReason(reason.trim());
        bookingRepository.save(booking);

        auditService.log("BOOKING_REJECTED", staffEmail,
                "Réservation #" + bookingId + " refusée — salle " + booking.getRoom().getRoomNumber(),
                AuditLog.SUCCESS, "status=EN_ATTENTE", "status=REFUSEE");

        notify(booking.getUser(), NotificationType.BOOKING_REJECTED, "Votre demande de réservation est refusée",
                "Votre demande pour la salle " + describe(booking) + " a été refusée."
                        + "\nMotif : " + booking.getDecisionReason());

        promoteWaitlist(booking.getRoom(), booking.getStartTime(), booking.getEndTime());
        return toResponse(booking);
    }

    /** RM-BOOK-02 / RM-PERS-02 — Un refus sans motif est rejeté (400). */
    static void ensureRejectReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BookingRuleException("Le motif du refus est obligatoire.");
        }
    }

    // =========================================================================
    // D5 — Expiration automatique (planificateur)
    // =========================================================================

    /**
     * D5 — Toutes les minutes : les demandes EN_ATTENTE dont l'échéance est atteinte passent
     * EXPIREE (l'étudiant est prévenu, le créneau est proposé à la liste d'attente) et les
     * inscriptions sur liste d'attente dont le créneau a commencé passent EXPIREE.
     * <p>
     * Ce planificateur ne touche jamais au statut des salles (D1).
     */
    @Scheduled(fixedRate = 60_000)
    @Transactional
    public void expireOverdue() {
        LocalDateTime now = LocalDateTime.now();

        for (Booking b : bookingRepository.findAllPending()) {
            if (!now.isBefore(rules.pendingDeadline(b))) {
                expire(b, now);
            }
        }

        for (WaitlistEntry w : waitlistRepository.findActiveStartedBefore(now)) {
            w.setStatus(WaitlistStatus.EXPIREE);
            waitlistRepository.save(w);
        }
    }

    private void expire(Booking booking, LocalDateTime now) {
        booking.setStatus(BookingStatus.EXPIREE);
        booking.setDecidedAt(now);
        bookingRepository.save(booking);

        auditService.log("BOOKING_EXPIRED", booking.getUser().getEmail(),
                "Réservation #" + booking.getId() + " expirée sans validation",
                AuditLog.SUCCESS, "status=EN_ATTENTE", "status=EXPIREE");
        log.info("[D5] Réservation #{} expirée (salle {})", booking.getId(), booking.getRoom().getRoomNumber());

        notify(booking.getUser(), NotificationType.BOOKING_EXPIRED, "Votre demande de réservation a expiré",
                "Votre demande pour la salle " + describe(booking)
                        + " n'a pas été validée à temps et a expiré. Le créneau a été libéré.");

        promoteWaitlist(booking.getRoom(), booking.getStartTime(), booking.getEndTime());
    }

    // =========================================================================
    // D1 / RG-PERS-05 — Salle mise en maintenance ou désactivée
    // =========================================================================

    /**
     * D1 — Annule les réservations futures d'une salle qui passe en maintenance ou est
     * désactivée (après confirmation du Personnel) et prévient leurs auteurs.
     */
    @Transactional
    public void cancelForRoomUnavailability(Room room, List<Booking> futureBookings,
                                            RoomStatus newStatus, String changedBy) {
        String why = newStatus == RoomStatus.EN_MAINTENANCE ? "mise en maintenance" : "désactivée";
        for (Booking b : futureBookings) {
            b.setStatus(BookingStatus.ANNULEE);
            b.setDecidedBy(changedBy);
            b.setDecidedAt(LocalDateTime.now());
            b.setDecisionReason("Salle " + why);
            bookingRepository.save(b);

            auditService.log("BOOKING_CANCELLED", changedBy,
                    "Réservation #" + b.getId() + " annulée : salle " + room.getRoomNumber() + " " + why,
                    AuditLog.SUCCESS);

            notify(b.getUser(), NotificationType.BOOKING_CANCELLED, "Votre réservation est annulée",
                    "Votre réservation pour la salle " + describe(b) + " est annulée : la salle a été " + why + ".");
        }
    }

    /** D2 — La salle n'est plus réservable : les inscriptions sur liste d'attente sont annulées. */
    @Transactional
    public void cancelWaitlistForRoom(Room room, RoomStatus newStatus) {
        for (WaitlistEntry w : waitlistRepository.findActiveByRoom(room.getId())) {
            w.setStatus(WaitlistStatus.ANNULEE);
            waitlistRepository.save(w);
            notify(w.getUser(), NotificationType.WAITLIST_CANCELLED, "Liste d'attente annulée",
                    "La salle " + room.getRoomNumber() + " n'est plus réservable (" + newStatus
                            + "). Votre inscription sur la liste d'attente du "
                            + w.getStartTime().format(FMT) + " est annulée.");
        }
    }

    // =========================================================================
    // Sprint 4 — ADMIN — Compte désactivé ou passé Admin
    // =========================================================================

    /**
     * RM-ADM-05 — Un compte désactivé (ou devenu Admin, qui ne réserve pas — D7) libère ses
     * créneaux : ses réservations futures EN_ATTENTE / CONFIRMEE sont annulées, ses inscriptions
     * sur liste d'attente fermées, et chaque créneau libéré est proposé à la liste d'attente (D2).
     *
     * @return nombre de réservations annulées
     */
    @Transactional
    public int releaseUserBookings(User user, String why, String actorEmail, boolean notifyOwner) {
        LocalDateTime now = LocalDateTime.now();
        List<Booking> future = bookingRepository.findFutureActiveByUser(user.getId(), now);
        for (Booking b : future) {
            b.setStatus(BookingStatus.ANNULEE);
            b.setDecidedBy(actorEmail);
            b.setDecidedAt(now);
            b.setDecisionReason(why);
            bookingRepository.save(b);

            auditService.log("BOOKING_CANCELLED", actorEmail,
                    "Réservation #" + b.getId() + " annulée : " + why, AuditLog.SUCCESS);
            if (notifyOwner) {
                notify(user, NotificationType.BOOKING_CANCELLED, "Votre réservation est annulée",
                        "Votre réservation pour la salle " + describe(b) + " est annulée : " + why + ".");
            }
        }
        for (WaitlistEntry w : waitlistRepository.findActiveByUser(user.getId())) {
            w.setStatus(WaitlistStatus.ANNULEE);
            waitlistRepository.save(w);
        }
        for (Booking b : future) {
            promoteWaitlist(b.getRoom(), b.getStartTime(), b.getEndTime());
        }
        return future.size();
    }

    // =========================================================================
    // D2 — Liste d'attente
    // =========================================================================

    /**
     * D2 — Inscrit l'utilisateur sur la liste d'attente d'un créneau déjà pris.
     * <ul>
     *   <li>Mêmes règles que la création (rôle, salle réservable, délai de 4 h pour un Étudiant)</li>
     *   <li>Le créneau doit être pris : s'il est libre, il faut réserver directement (400)</li>
     *   <li>Pas de doublon sur le même créneau, ni d'inscription sur un créneau déjà réservé par soi (409)</li>
     * </ul>
     */
    @Transactional
    public WaitlistResponse joinWaitlist(WaitlistRequest request, String email) {
        validateSlot(request.startTime(), request.endTime());

        User user = getUser(email);
        String role = roleOf(user);
        ensureCanBook(role);

        Room room = getBookableRoom(request.roomId(), role);
        ensureStudentNotice(role, request.startTime(), LocalDateTime.now());
        ensureMaxDuration(role, request.startTime(), request.endTime());

        if (!bookingRepository.existsConflict(room.getId(), request.startTime(), request.endTime(), null)) {
            throw new BookingRuleException("Ce créneau est libre : réservez-le directement.");
        }
        if (bookingRepository.existsUserBookingOnSlot(room.getId(), user.getId(),
                request.startTime(), request.endTime())) {
            throw new WaitlistConflictException("Vous avez déjà une réservation sur ce créneau.");
        }
        if (waitlistRepository.existsByUserIdAndRoomIdAndStartTimeAndEndTimeAndStatus(
                user.getId(), room.getId(), request.startTime(), request.endTime(), WaitlistStatus.ACTIVE)) {
            throw new WaitlistConflictException("Vous êtes déjà sur la liste d'attente de ce créneau.");
        }

        WaitlistEntry entry = new WaitlistEntry();
        entry.setUser(user);
        entry.setRoom(room);
        entry.setStartTime(request.startTime());
        entry.setEndTime(request.endTime());
        entry.setReason(request.reason());
        entry.setStatus(WaitlistStatus.ACTIVE);
        entry.setCreatedAt(LocalDateTime.now());
        WaitlistEntry saved = waitlistRepository.save(entry);

        auditService.log("WAITLIST_JOINED", email,
                "Liste d'attente salle " + room.getRoomNumber() + " du " + request.startTime()
                        + " au " + request.endTime(), AuditLog.SUCCESS);

        return toWaitlistResponse(saved);
    }

    /** D2 — Inscriptions de l'utilisateur connecté. */
    @Transactional(readOnly = true)
    public Page<WaitlistResponse> findMyWaitlist(String email, Pageable pageable) {
        return waitlistRepository.findByUserEmail(email, pageable).map(this::toWaitlistResponse);
    }

    /** D2 — L'utilisateur quitte une liste d'attente. */
    @Transactional
    public WaitlistResponse leaveWaitlist(Long entryId, String email) {
        WaitlistEntry entry = waitlistRepository.findById(entryId)
                .orElseThrow(() -> new BookingRuleException("Inscription introuvable : " + entryId));
        if (!entry.getUser().getEmail().equals(email)) {
            throw new AccessDeniedException("Vous ne pouvez retirer que vos propres inscriptions.");
        }
        if (entry.getStatus() != WaitlistStatus.ACTIVE) {
            throw new BookingRuleException("Cette inscription n'est plus active.");
        }
        entry.setStatus(WaitlistStatus.ANNULEE);
        waitlistRepository.save(entry);
        return toWaitlistResponse(entry);
    }

    /**
     * D2 — Un créneau de la salle vient de se libérer : il est attribué aux inscrits dont le
     * créneau chevauche la plage libérée, Professeurs et Personnel d'abord, puis Étudiants,
     * chacun dans l'ordre d'inscription. Chaque inscrit servi reçoit une réservation
     * (CONFIRMEE pour un Professeur ou le Personnel, EN_ATTENTE pour un Étudiant — D3).
     * Un inscrit dont le créneau ne tient plus (pris, trop proche pour un Étudiant) est passé.
     */
    @Transactional
    public void promoteWaitlist(Room room, LocalDateTime freedStart, LocalDateTime freedEnd) {
        if (room.getStatus() != RoomStatus.DISPONIBLE && room.getStatus() != RoomStatus.OCCUPEE) {
            return;
        }
        List<WaitlistEntry> candidates = new ArrayList<>(
                waitlistRepository.findActiveOverlapping(room.getId(), freedStart, freedEnd));
        if (candidates.isEmpty()) return;

        // Tri stable : priorité au rôle, l'ordre d'inscription est conservé à priorité égale
        candidates.sort(Comparator.comparingInt(w -> isStudent(roleOf(w.getUser())) ? 1 : 0));

        LocalDateTime now = LocalDateTime.now();
        for (WaitlistEntry entry : candidates) {
            String role = roleOf(entry.getUser());

            if (!entry.getStartTime().isAfter(now)
                    || (isStudent(role) && entry.getStartTime().isBefore(rules.earliestStudentStart(now)))) {
                entry.setStatus(WaitlistStatus.EXPIREE);
                waitlistRepository.save(entry);
                continue;
            }
            if (bookingRepository.existsConflict(room.getId(), entry.getStartTime(), entry.getEndTime(), null)) {
                continue; // toujours pris : l'inscrit garde sa place
            }

            Booking booking = new Booking();
            booking.setUser(entry.getUser());
            booking.setRoom(room);
            booking.setStartTime(entry.getStartTime());
            booking.setEndTime(entry.getEndTime());
            booking.setReason(entry.getReason());
            booking.setCreatedAt(now);
            booking.setStatus(isStudent(role) ? BookingStatus.EN_ATTENTE : BookingStatus.CONFIRMEE);
            if (booking.getStatus() == BookingStatus.CONFIRMEE) booking.setDecidedAt(now);
            Booking saved = bookingRepository.save(booking);

            entry.setStatus(WaitlistStatus.SERVIE);
            entry.setBookingId(saved.getId());
            waitlistRepository.save(entry);

            auditService.log("WAITLIST_SERVED", entry.getUser().getEmail(),
                    "Liste d'attente servie → réservation #" + saved.getId() + " (" + saved.getStatus()
                            + ") salle " + room.getRoomNumber(), AuditLog.SUCCESS);

            notify(entry.getUser(), NotificationType.WAITLIST_SERVED, "Un créneau s'est libéré pour vous",
                    "Le créneau que vous attendiez pour la salle " + describe(saved) + " s'est libéré. "
                            + (saved.getStatus() == BookingStatus.CONFIRMEE
                               ? "Votre réservation est confirmée."
                               : "Votre demande est en attente de validation par le Personnel."));
        }
    }

    // =========================================================================
    // SC-124 / SC-128 — Consultation
    // =========================================================================

    @Transactional(readOnly = true)
    public Page<BookingResponse> findMyHistory(
            String email,
            LocalDateTime fromDate,
            LocalDateTime toDate,
            String roomName,
            Pageable pageable) {

        LocalDateTime now = LocalDateTime.now();
        String roomFilter = (roomName != null && !roomName.isBlank()) ? roomName.trim() : null;

        return bookingRepository
                .findHistoryByUser(email, now, fromDate, toDate, roomFilter, pageable)
                .map(this::toResponse);
    }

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
    // SC-127 — Vérification de disponibilité d'un créneau
    // =========================================================================

    @Transactional(readOnly = true)
    public SlotAvailabilityResponse checkAvailability(
            Long roomId, LocalDateTime startTime, LocalDateTime endTime) {
        return checkAvailability(roomId, startTime, endTime, null);
    }

    /**
     * Variante qui tient compte du rôle : pour un Professeur ou le Personnel, un créneau pris
     * seulement par des demandes étudiantes EN_ATTENTE est disponible (priorité enseignant).
     */
    @Transactional(readOnly = true)
    public SlotAvailabilityResponse checkAvailability(
            Long roomId, LocalDateTime startTime, LocalDateTime endTime, String email) {

        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RoomNotFoundException(roomId));

        if (room.getStatus() == RoomStatus.EN_MAINTENANCE
                || room.getStatus() == RoomStatus.DESACTIVEE) {
            return new SlotAvailabilityResponse(
                    false, roomId, startTime, endTime,
                    "La salle « " + room.getRoomNumber()
                            + " » n'est pas réservable (statut : " + room.getStatus() + ").");
        }

        String role = email == null ? ROLE_ETUDIANT
                : userRepository.findByEmail(email).map(BookingService::roleOf).orElse(ROLE_ETUDIANT);
        List<Booking> blocking = bookingRepository.findBlocking(roomId, startTime, endTime, null);
        boolean conflict = !blocking.isEmpty()
                && (isStudent(role) || !blocking.stream().allMatch(BookingService::yieldsToTeacher));

        if (!conflict && !blocking.isEmpty()) {
            return new SlotAvailabilityResponse(true, roomId, startTime, endTime,
                    "Ce créneau est demandé par un étudiant (en attente de validation). "
                            + "En tant qu'enseignant, vous êtes prioritaire : sa demande sera refusée.");
        }

        return new SlotAvailabilityResponse(
                !conflict,
                roomId,
                startTime,
                endTime,
                conflict
                        ? "Ce créneau chevauche une réservation existante. Vous pouvez vous inscrire sur la liste d'attente."
                        : "Ce créneau est disponible.");
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void validateSlot(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || !start.isBefore(end)) {
            throw new BookingRuleException("La date de début doit être antérieure à la date de fin.");
        }
    }

    /** Motif enregistré sur une demande étudiante qui cède sa place à un enseignant. */
    static final String PRIORITY_REASON =
            "Créneau attribué en priorité à un enseignant.";

    /**
     * Vérifie que le créneau est libre pour ce rôle (priorité enseignant).
     * <ul>
     *   <li>Créneau libre : rien à faire.</li>
     *   <li>Professeur ou Personnel, et le créneau n'est pris que par des demandes étudiantes
     *       encore EN_ATTENTE : ces demandes sont refusées (motif {@link #PRIORITY_REASON})
     *       et leurs auteurs notifiés.</li>
     *   <li>Sinon (Étudiant, réservation CONFIRMEE, demande d'un enseignant) : 409.</li>
     * </ul>
     */
    private void claimSlot(Long roomId, LocalDateTime start, LocalDateTime end,
                           String role, String email, LocalDateTime now) {
        List<Booking> blocking = bookingRepository.findBlocking(roomId, start, end, null);
        if (blocking.isEmpty()) return;
        if (isStudent(role) || !blocking.stream().allMatch(BookingService::yieldsToTeacher)) {
            throw new BookingConflictException();
        }
        for (Booking b : blocking) {
            b.setStatus(BookingStatus.REFUSEE);
            b.setDecidedBy(email);
            b.setDecidedAt(now);
            b.setDecisionReason(PRIORITY_REASON);
            bookingRepository.save(b);

            auditService.log("BOOKING_PREEMPTED", email,
                    "Demande #" + b.getId() + " refusée (priorité enseignant) — salle "
                            + b.getRoom().getRoomNumber(),
                    AuditLog.SUCCESS, "status=EN_ATTENTE", "status=REFUSEE");

            notify(b.getUser(), NotificationType.BOOKING_REJECTED, "Votre demande de réservation est refusée",
                    "Votre demande pour la salle " + describe(b) + " a été refusée : le créneau a été "
                            + "attribué en priorité à un enseignant. Vous pouvez choisir un autre créneau "
                            + "ou vous inscrire sur la liste d'attente.");
        }
    }

    /** Une demande cède sa place à un enseignant si elle est EN_ATTENTE et vient d'un Étudiant. */
    static boolean yieldsToTeacher(Booking b) {
        return b.getStatus() == BookingStatus.EN_ATTENTE && isStudent(roleOf(b.getUser()));
    }

    private User getUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException(email));
    }

    static String roleOf(User user) {
        return user.getRole() != null ? user.getRole().getName() : "";
    }

    static boolean isStudent(String role) {
        return ROLE_ETUDIANT.equals(role);
    }

    /** D7 — Seuls l'Étudiant, le Professeur et le Personnel réservent. */
    private void ensureCanBook(String role) {
        if (!ROLE_ETUDIANT.equals(role) && !ROLE_PROFESSEUR.equals(role) && !ROLE_PERSONNEL.equals(role)) {
            throw new AccessDeniedException("Ce rôle ne peut pas réserver de salle.");
        }
    }

    /** D10 — Salle visible pour le rôle et en service. */
    private Room getBookableRoom(Long roomId, String role) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RoomNotFoundException(roomId));
        if (room.getStatus() == RoomStatus.DESACTIVEE && RoomService.hidesDisabledRooms(role)) {
            throw new RoomNotFoundException(roomId);
        }
        if (room.getStatus() == RoomStatus.EN_MAINTENANCE || room.getStatus() == RoomStatus.DESACTIVEE) {
            throw new RoomNotAvailableException(room.getRoomNumber(), room.getStatus().name());
        }
        return room;
    }

    /** D5 — Un Étudiant demande au moins 4 h avant le début du créneau. */
    private void ensureStudentNotice(String role, LocalDateTime start, LocalDateTime now) {
        if (isStudent(role) && start.isBefore(rules.earliestStudentStart(now))) {
            throw new BookingRuleException("Une demande de réservation doit être faite au moins "
                    + rules.getStudentMinNoticeHours() + " h avant le début du créneau.");
        }
    }

    /** Sprint 5 — RM-PARAM — Durée maximale d'un créneau (Étudiant, Professeur ; le Personnel n'est pas limité). */
    private void ensureMaxDuration(String role, LocalDateTime start, LocalDateTime end) {
        if (ROLE_PERSONNEL.equals(role)) return;
        long max = rules.getMaxBookingHours();
        if (java.time.Duration.between(start, end).compareTo(java.time.Duration.ofHours(max)) > 0) {
            throw new BookingRuleException("Une réservation ne peut pas dépasser " + max + " h.");
        }
    }

    /**
     * Sprint 5 — RM-PARAM — Quotas à la création (le Personnel n'est pas limité) :
     * demandes en attente à venir d'un étudiant, réservations à venir d'un étudiant ou d'un professeur.
     * Les réservations créées depuis la liste d'attente (D2) ne sont pas bloquées par les quotas.
     */
    private void ensureQuotas(User user, String role, LocalDateTime now) {
        if (ROLE_PERSONNEL.equals(role)) return;
        if (isStudent(role)) {
            long maxPending = rules.getStudentMaxPending();
            if (bookingRepository.countFutureByUserAndStatus(user.getId(), BookingStatus.EN_ATTENTE, now) >= maxPending) {
                throw new BookingRuleException("Vous avez déjà " + maxPending + " demande(s) en attente : "
                        + "attendez qu'elles soient traitées ou annulez-en une.");
            }
        }
        long maxActive = rules.getMaxActiveBookings();
        if (bookingRepository.countFutureActiveByUser(user.getId(), now) >= maxActive) {
            throw new BookingRuleException("Vous avez atteint la limite de " + maxActive
                    + " réservations à venir.");
        }
    }

    private Booking getOwnedBooking(Long bookingId, String email, String verb) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
        if (!booking.getUser().getEmail().equals(email)) {
            throw new AccessDeniedException("Vous ne pouvez " + verb + " que vos propres réservations.");
        }
        return booking;
    }

    /** D3 / D5 — Demande encore en attente, non commencée et non expirée. */
    private Booking getPendingForDecision(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
        if (booking.getStatus() != BookingStatus.EN_ATTENTE) {
            throw new BookingRuleException("Seule une demande en attente peut être validée ou refusée "
                    + "(statut actuel : " + booking.getStatus() + ").");
        }
        if (!LocalDateTime.now().isBefore(rules.pendingDeadline(booking))) {
            // Le planificateur la passera EXPIREE dans la minute
            throw new BookingRuleException("Cette demande a expiré : elle ne peut plus être validée.");
        }
        return booking;
    }

    private void notifyCreated(Booking booking) {
        if (booking.getStatus() == BookingStatus.CONFIRMEE) {
            notify(booking.getUser(), NotificationType.BOOKING_CREATED, "Réservation confirmée",
                    "Votre réservation pour la salle " + describe(booking) + " est confirmée.");
        } else {
            notify(booking.getUser(), NotificationType.BOOKING_CREATED, "Demande de réservation enregistrée",
                    "Votre demande pour la salle " + describe(booking) + " est en attente de validation "
                            + "par le Personnel. Sans réponse, elle expirera le "
                            + rules.pendingDeadline(booking).format(FMT) + ".");
        }
    }

    /** Sprint 4 — NOTIF — notification in-app (cloche) + email. */
    private void notify(User user, NotificationType type, String subject, String text) {
        notificationService.notify(user, type, subject, text, "/mes-reservations");
    }

    private static String describe(Booking b) {
        return b.getRoom().getRoomNumber() + " du " + b.getStartTime().format(FMT)
                + " au " + b.getEndTime().format(FMT);
    }

    private BookingResponse toResponse(Booking b) {
        Room room = b.getRoom();
        User user = b.getUser();
        return new BookingResponse(
                b.getId(),
                room.getId(),
                room.getName() != null ? room.getName() : room.getRoomNumber(),
                room.getRoomNumber(),
                room.getBuilding() != null ? room.getBuilding().getName() : null,
                room.getCapacity(),
                b.getStartTime(),
                b.getEndTime(),
                b.getStatus(),
                b.getReason(),
                b.getCreatedAt(),
                b.getStatus() == BookingStatus.EN_ATTENTE ? rules.pendingDeadline(b) : null,
                b.getDecisionReason(),
                user.getFirstName() + " " + user.getLastName(),
                user.getEmail(),
                roleOf(user)
        );
    }

    private WaitlistResponse toWaitlistResponse(WaitlistEntry w) {
        Room room = w.getRoom();
        Integer position = null;
        if (w.getStatus() == WaitlistStatus.ACTIVE) {
            List<WaitlistEntry> queue = new ArrayList<>(
                    waitlistRepository.findActiveOverlapping(room.getId(), w.getStartTime(), w.getEndTime()));
            queue.sort(Comparator.comparingInt(e -> isStudent(roleOf(e.getUser())) ? 1 : 0));
            for (int i = 0; i < queue.size(); i++) {
                if (queue.get(i).getId().equals(w.getId())) { position = i + 1; break; }
            }
        }
        return new WaitlistResponse(
                w.getId(),
                room.getId(),
                room.getName() != null ? room.getName() : room.getRoomNumber(),
                room.getRoomNumber(),
                room.getBuilding() != null ? room.getBuilding().getName() : null,
                w.getStartTime(),
                w.getEndTime(),
                w.getStatus(),
                position,
                w.getBookingId(),
                w.getReason(),
                w.getCreatedAt()
        );
    }
}
