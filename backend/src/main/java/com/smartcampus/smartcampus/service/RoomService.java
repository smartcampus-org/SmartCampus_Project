package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.*;
import com.smartcampus.smartcampus.repository.*;

import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * BACKEND 2 / BACKEND 3 / BACKEND 5 — Gestion complète des salles.
 * <ul>
 *   <li>D1  : le statut enregistré est DISPONIBLE, EN_MAINTENANCE ou DESACTIVEE ;
 *             OCCUPEE est calculé à partir des réservations CONFIRMEE en cours</li>
 *   <li>D10 : Étudiant et Professeur voient les salles EN_MAINTENANCE (non réservables)
 *             mais pas les salles DESACTIVEE (404)</li>
 *   <li>D1 / RG-PERS-05 : mise en maintenance ou désactivation bloquée par une réservation
 *             en cours ; les réservations futures sont annulées après confirmation</li>
 * </ul>
 */
@Service
public class RoomService {

    private static final String ROLE_ETUDIANT   = "ROLE_ETUDIANT";
    private static final String ROLE_PROFESSEUR = "ROLE_PROFESSEUR";

    /** D10 — Étudiant et Professeur ne voient pas les salles désactivées. */
    public static boolean hidesDisabledRooms(String userRole) {
        return ROLE_ETUDIANT.equals(userRole) || ROLE_PROFESSEUR.equals(userRole)
                || "ETUDIANT".equals(userRole) || "PROFESSEUR".equals(userRole);
    }

    private final RoomRepository              roomRepository;
    private final BuildingRepository          buildingRepository;
    private final RoomStatusHistoryRepository historyRepository;
    private final BuildingService             buildingService;
    private final AuditService                auditService;
    private final BookingRepository           bookingRepository;
    private final BookingService              bookingService;

    public RoomService(
            RoomRepository roomRepository,
            BuildingRepository buildingRepository,
            RoomStatusHistoryRepository historyRepository,
            BuildingService buildingService,
            AuditService auditService,
            BookingRepository bookingRepository,
            @Lazy BookingService bookingService
    ) {
        this.roomRepository     = roomRepository;
        this.buildingRepository = buildingRepository;
        this.historyRepository  = historyRepository;
        this.buildingService    = buildingService;
        this.auditService       = auditService;
        this.bookingRepository  = bookingRepository;
        this.bookingService     = bookingService;
    }

    // =========================================================================
    // D1 — Occupation calculée
    // =========================================================================

    /** D1 — Identifiants des salles occupées maintenant (réservation CONFIRMEE en cours). */
    public Set<Long> occupiedRoomIds() {
        List<Long> ids = bookingRepository.findOccupiedRoomIds(LocalDateTime.now());
        return ids == null ? Set.of() : new HashSet<>(ids);
    }

    /**
     * D1 — Statut affiché d'une salle : OCCUPEE si elle est en service et qu'une réservation
     * confirmée est en cours, sinon son statut enregistré.
     */
    public static RoomStatus effectiveStatus(Room room, Set<Long> occupiedIds) {
        RoomStatus stored = room.getStatus() == RoomStatus.OCCUPEE ? RoomStatus.DISPONIBLE : room.getStatus();
        if (stored == RoomStatus.DISPONIBLE && occupiedIds.contains(room.getId())) {
            return RoomStatus.OCCUPEE;
        }
        return stored;
    }

    // =========================================================================
    // BACKEND 2 — Consultation et recherche
    // =========================================================================

    /**
     * Liste paginée des salles. D10 : DESACTIVEE masquée pour Étudiant/Professeur.
     *
     * @param userRole rôle Spring Security (ex : "ROLE_ETUDIANT")
     */
    public Page<RoomSummaryResponse> findAll(Pageable pageable, String userRole) {
        return search(null, null, null, null, null, pageable, userRole);
    }

    /**
     * Détail complet d'une salle. D10 : une salle DESACTIVEE renvoie 404 à l'Étudiant
     * et au Professeur ; une salle EN_MAINTENANCE reste visible.
     */
    public RoomDetailResponse findById(Long id, String userRole) {
        Room room = getVisibleOrThrow(id, userRole);
        return toDetail(room, occupiedRoomIds());
    }

    /**
     * Recherche multi-critères. Le filtre {@code status} accepte les quatre valeurs affichées :
     * DISPONIBLE (= en service et libre maintenant) et OCCUPEE (= en service et occupée maintenant)
     * sont calculés (D1).
     */
    public Page<RoomSummaryResponse> search(
            String keyword,
            RoomStatus status,
            RoomType type,
            Long buildingId,
            Integer minCapacity,
            Pageable pageable,
            String userRole
    ) {
        boolean hideDisabled = hidesDisabledRooms(userRole);
        if (hideDisabled && status == RoomStatus.DESACTIVEE) {
            return Page.empty(pageable);
        }

        RoomStatus storedStatus = status;
        Boolean    occupied     = null;
        if (status == RoomStatus.OCCUPEE) {
            storedStatus = RoomStatus.DISPONIBLE;
            occupied     = Boolean.TRUE;
        } else if (status == RoomStatus.DISPONIBLE) {
            occupied     = Boolean.FALSE;
        }

        Set<Long> occupiedIds = occupiedRoomIds();
        return roomRepository
                .search(blankToNull(keyword), storedStatus, type, buildingId, minCapacity,
                        hideDisabled, occupied, LocalDateTime.now(), pageable)
                .map(r -> toSummary(r, occupiedIds));
    }

    // =========================================================================
    // SC-40 — Salles disponibles (en service et libres maintenant)
    // =========================================================================

    public List<RoomSummaryResponse> findAvailable() {
        Set<Long> occupiedIds = occupiedRoomIds();
        return roomRepository.findAvailable()
                .stream()
                .filter(r -> !occupiedIds.contains(r.getId()))
                .map(r -> toSummary(r, occupiedIds))
                .toList();
    }

    // =========================================================================
    // SC-50 — Statistiques (statuts affichés, D1)
    // =========================================================================

    public RoomStatsResponse getStats() {
        List<Room> all = roomRepository.findAllWithBuilding();
        Set<Long> occupiedIds = occupiedRoomIds();

        long total       = all.size();
        long disponible  = count(all, RoomStatus.DISPONIBLE, occupiedIds);
        long occupee     = count(all, RoomStatus.OCCUPEE, occupiedIds);
        long maintenance = count(all, RoomStatus.EN_MAINTENANCE, occupiedIds);
        long desactivee  = count(all, RoomStatus.DESACTIVEE, occupiedIds);
        long actives     = total - desactivee;
        double taux      = actives > 0 ? Math.round((double) disponible / actives * 1000.0) / 10.0 : 0.0;

        Map<Long, List<Room>> parBatiment = all.stream()
                .collect(java.util.stream.Collectors.groupingBy(r -> r.getBuilding().getId()));

        List<RoomStatsResponse.BuildingStats> buildingStats = parBatiment.entrySet().stream()
                .map(entry -> {
                    List<Room> rooms = entry.getValue();
                    String name = rooms.get(0).getBuilding().getName();
                    return new RoomStatsResponse.BuildingStats(
                            entry.getKey(), name,
                            rooms.size(),
                            count(rooms, RoomStatus.DISPONIBLE, occupiedIds),
                            count(rooms, RoomStatus.OCCUPEE, occupiedIds),
                            count(rooms, RoomStatus.EN_MAINTENANCE, occupiedIds),
                            count(rooms, RoomStatus.DESACTIVEE, occupiedIds)
                    );
                })
                .sorted(java.util.Comparator.comparing(RoomStatsResponse.BuildingStats::buildingName))
                .toList();

        return new RoomStatsResponse(total, disponible, occupee, maintenance,
                desactivee, taux, buildingStats);
    }

    private static long count(List<Room> rooms, RoomStatus status, Set<Long> occupiedIds) {
        return rooms.stream().filter(r -> effectiveStatus(r, occupiedIds) == status).count();
    }

    // =========================================================================
    // BACKEND 3 — Création
    // =========================================================================

    @Transactional
    public RoomDetailResponse create(RoomRequest request) {
        Building building = buildingRepository.findById(request.buildingId())
                .orElseThrow(() -> new BuildingNotFoundException(request.buildingId()));

        if (roomRepository.existsByRoomNumberAndBuildingId(
                request.roomNumber(), request.buildingId())) {
            throw new RoomNumberAlreadyExistsException(request.roomNumber(), building.getName());
        }

        // D1 — OCCUPEE n'est jamais enregistré ; une salle créée est en service par défaut
        if (request.status() == RoomStatus.OCCUPEE) {
            throw new InvalidStatusTransitionException("(création)", RoomStatus.OCCUPEE.name());
        }

        Room room = new Room();
        applyRequest(room, request, building);
        room.setStatus(request.status() != null ? request.status() : RoomStatus.DISPONIBLE);
        return toDetail(roomRepository.save(room), occupiedRoomIds());
    }

    // =========================================================================
    // BACKEND 3 — Modification
    // =========================================================================

    @Transactional
    public RoomDetailResponse update(Long id, RoomRequest request) {
        Room room = getOrThrow(id);
        Building building = buildingRepository.findById(request.buildingId())
                .orElseThrow(() -> new BuildingNotFoundException(request.buildingId()));

        // Vérifie l'unicité uniquement si le numéro ou le bâtiment change
        boolean numberChanged  = !room.getRoomNumber().equals(request.roomNumber());
        boolean buildingChanged = !room.getBuilding().getId().equals(request.buildingId());

        if ((numberChanged || buildingChanged)
                && roomRepository.existsByRoomNumberAndBuildingId(
                request.roomNumber(), request.buildingId())) {
            throw new RoomNumberAlreadyExistsException(request.roomNumber(), building.getName());
        }

        // RG-PERS-03 — le statut ne change que par PATCH /status (règles + historique) :
        // le champ status de la requête est ignoré en modification.
        applyRequest(room, request, building);
        return toDetail(roomRepository.save(room), occupiedRoomIds());
    }

    // =========================================================================
    // BACKEND 3 — Suppression (soft delete — RM-ROOM-09)
    // =========================================================================

    /**
     * RM-ROOM-09 — Pas de suppression physique.
     * Désactiver la salle revient à la passer en DESACTIVEE.
     */
    @Transactional
    public void delete(Long id, String changedBy, boolean confirmCancellation) {
        getOrThrow(id);
        StatusChangeRequest deactivate = new StatusChangeRequest(RoomStatus.DESACTIVEE,
                "Désactivation de la salle", confirmCancellation);
        changeStatus(id, deactivate, changedBy);
    }

    @Transactional
    public void delete(Long id, String changedBy) {
        delete(id, changedBy, false);
    }

    // =========================================================================
    // BACKEND 5 — Changement de statut avec historique et règles (RM-ROOM-04/05)
    // =========================================================================

    /**
     * D1 — Changement du statut administratif d'une salle.
     * <ul>
     *   <li>Statuts acceptés : DISPONIBLE, EN_MAINTENANCE, DESACTIVEE. OCCUPEE est calculé → 409.</li>
     *   <li>Changer vers le statut actuel → 409 (aucune ligne d'historique inutile).</li>
     *   <li>EN_MAINTENANCE / DESACTIVEE avec une réservation en cours → 409.</li>
     *   <li>EN_MAINTENANCE / DESACTIVEE avec des réservations futures → 409 sauf si
     *       {@code confirmCancellation} : elles sont alors annulées et les utilisateurs prévenus.</li>
     *   <li>Chaque changement est tracé (historique + journal d'audit).</li>
     * </ul>
     */
    @Transactional
    public RoomDetailResponse changeStatus(Long roomId, StatusChangeRequest request,
                                           String changedBy) {
        Room room = getOrThrow(roomId);
        // Anciennes données : un OCCUPEE enregistré vaut « en service »
        RoomStatus oldStatus = room.getStatus() == RoomStatus.OCCUPEE ? RoomStatus.DISPONIBLE : room.getStatus();
        RoomStatus newStatus = request.newStatus();

        if (newStatus == RoomStatus.OCCUPEE) {
            throw new InvalidStatusTransitionException(oldStatus.name(), newStatus.name()
                    + " (calculé automatiquement à partir des réservations)");
        }
        if (newStatus == oldStatus) {
            throw new InvalidStatusTransitionException(oldStatus.name(), newStatus.name()
                    + " (la salle a déjà ce statut)");
        }

        if (newStatus == RoomStatus.EN_MAINTENANCE || newStatus == RoomStatus.DESACTIVEE) {
            LocalDateTime now = LocalDateTime.now();
            if (bookingRepository.existsOngoingConfirmed(roomId, now)) {
                throw new RoomHasBookingsException(
                        "La salle « " + room.getRoomNumber() + " » est occupée par une réservation en cours. "
                        + "Attendez la fin de la réservation pour la passer en " + newStatus + ".", 0);
            }
            List<Booking> future = bookingRepository.findFutureActiveByRoom(roomId, now);
            if (!future.isEmpty()) {
                if (!request.cancellationConfirmed()) {
                    throw new RoomHasBookingsException(
                            "La salle « " + room.getRoomNumber() + " » a " + future.size()
                            + " réservation(s) à venir. Confirmez pour les annuler et prévenir les utilisateurs.",
                            future.size());
                }
                bookingService.cancelForRoomUnavailability(room, future, newStatus, changedBy);
            }
            bookingService.cancelWaitlistForRoom(room, newStatus);
        }

        RoomStatusHistory history = new RoomStatusHistory();
        history.setRoom(room);
        history.setOldStatus(oldStatus);
        history.setNewStatus(newStatus);
        history.setChangedBy(changedBy);
        history.setReason(request.reason());
        historyRepository.save(history);

        room.setStatus(newStatus);
        RoomDetailResponse result = toDetail(roomRepository.save(room), occupiedRoomIds());

        auditService.log(AuditLog.STATUS_CHANGE, changedBy,
                "Salle " + room.getRoomNumber() + " : " + oldStatus + " → " + newStatus,
                AuditLog.SUCCESS,
                "roomId=" + roomId + ", status=" + oldStatus,
                "roomId=" + roomId + ", status=" + newStatus);

        return result;
    }

    /**
     * Retourne l'historique paginé des changements de statut d'une salle.
     */
    public Page<StatusHistoryResponse> getStatusHistory(Long roomId, Pageable pageable) {
        getOrThrow(roomId); // vérifie que la salle existe
        return historyRepository.findByRoomId(roomId, pageable)
                .map(this::toHistoryResponse);
    }

    // =========================================================================
    // BACKEND 6 — Export CSV (données brutes, formattage dans le controller)
    // =========================================================================

    /**
     * D10 — Les étudiants et professeurs n'exportent pas les salles DESACTIVEE.
     */
    public List<Room> findAllForExport(String userRole) {
        List<Room> rooms = roomRepository.findAllWithEquipmentsAndBuilding();
        if (hidesDisabledRooms(userRole)) {
            return rooms.stream()
                    .filter(r -> r.getStatus() != RoomStatus.DESACTIVEE)
                    .toList();
        }
        return rooms;
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    public Room getOrThrow(Long id) {
        return roomRepository.findById(id)
                .orElseThrow(() -> new RoomNotFoundException(id));
    }

    /** D10 — Comme {@link #getOrThrow} mais 404 si la salle est désactivée et le rôle restreint. */
    public Room getVisibleOrThrow(Long id, String userRole) {
        Room room = getOrThrow(id);
        if (hidesDisabledRooms(userRole) && room.getStatus() == RoomStatus.DESACTIVEE) {
            throw new RoomNotFoundException(id);
        }
        return room;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void applyRequest(Room room, RoomRequest req, Building building) {
        room.setRoomNumber(req.roomNumber());
        room.setName(req.name());
        room.setBuilding(building);
        room.setFloor(req.floor());
        room.setCapacity(req.capacity());
        room.setType(req.type());
        room.setDescription(req.description());
    }

    RoomSummaryResponse toSummary(Room r, Set<Long> occupiedIds) {
        return new RoomSummaryResponse(
                r.getId(),
                r.getRoomNumber(),
                r.getName(),
                r.getBuilding().getName(),
                r.getBuilding().getId(),
                r.getFloor(),
                r.getCapacity(),
                r.getType(),
                effectiveStatus(r, occupiedIds),
                r.getEquipments().size(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private RoomDetailResponse toDetail(Room r, Set<Long> occupiedIds) {
        List<EquipmentResponse> equipments = r.getEquipments()
                .stream()
                .map(e -> new EquipmentResponse(
                        e.getId(), e.getName(), e.getType(),
                        e.getQuantity(), e.isFunctional(), e.getNotes(),
                        r.getId()))
                .toList();

        return new RoomDetailResponse(
                r.getId(),
                r.getRoomNumber(),
                r.getName(),
                buildingService.toResponse(r.getBuilding()),
                r.getFloor(),
                r.getCapacity(),
                r.getType(),
                effectiveStatus(r, occupiedIds),
                r.getDescription(),
                equipments,
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private StatusHistoryResponse toHistoryResponse(RoomStatusHistory h) {
        return new StatusHistoryResponse(
                h.getId(),
                h.getRoom().getId(),
                h.getOldStatus(),
                h.getNewStatus(),
                h.getChangedBy(),
                h.getReason(),
                h.getChangedAt()
        );
    }
}
