package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.*;
import com.smartcampus.smartcampus.repository.*;

import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * BACKEND 2 / BACKEND 3 / BACKEND 5 / RM-ROOM-06 — Gestion complète des salles.
 * <ul>
 *   <li>BACKEND 2 : consultation et recherche paginée</li>
 *   <li>BACKEND 3 : création, modification, suppression (soft delete)</li>
 *   <li>BACKEND 5 : changement de statut avec historique et règles de transition</li>
 *   <li>RM-ROOM-06 : EN_MAINTENANCE et DESACTIVEE invisibles pour Étudiant/Professeur</li>
 * </ul>
 */
@Service
public class RoomService {

    /** Rôle étudiant — DESACTIVEE et EN_MAINTENANCE lui sont masquées (RM-ROOM-06). */
    private static final String ROLE_ETUDIANT   = "ROLE_ETUDIANT";
    private static final String ROLE_PROFESSEUR = "ROLE_PROFESSEUR";

    /** Statuts non visibles pour Étudiant et Professeur (RM-ROOM-06). */
    private static final java.util.Set<RoomStatus> RESTRICTED_STATUSES =
            java.util.Set.of(RoomStatus.DESACTIVEE, RoomStatus.EN_MAINTENANCE);

    private boolean isRestricted(String userRole) {
        return ROLE_ETUDIANT.equals(userRole) || ROLE_PROFESSEUR.equals(userRole);
    }

    private final RoomRepository              roomRepository;
    private final BuildingRepository          buildingRepository;
    private final RoomStatusHistoryRepository historyRepository;
    private final BuildingService             buildingService;
    private final AuditService                auditService;

    public RoomService(
            RoomRepository roomRepository,
            BuildingRepository buildingRepository,
            RoomStatusHistoryRepository historyRepository,
            BuildingService buildingService,
            AuditService auditService
    ) {
        this.roomRepository    = roomRepository;
        this.buildingRepository = buildingRepository;
        this.historyRepository = historyRepository;
        this.buildingService   = buildingService;
        this.auditService      = auditService;
    }

    // =========================================================================
    // BACKEND 2 — Consultation et recherche
    // =========================================================================

    /**
     * Retourne toutes les salles sous forme résumée, avec pagination.
     * <p>
     * RM-ROOM-06 — Visibilité selon le rôle :
     * <ul>
     *   <li>ETUDIANT / PROFESSEUR : voient DISPONIBLE et OCCUPEE uniquement</li>
     *   <li>PERSONNEL / ADMIN     : voient tous les statuts</li>
     * </ul>
     *
     * @param pageable  pagination et tri
     * @param userRole  rôle Spring Security (ex: "ROLE_ETUDIANT")
     */
    public Page<RoomSummaryResponse> findAll(Pageable pageable, String userRole) {
        if (isRestricted(userRole)) {
            // RM-ROOM-06 : DESACTIVEE et EN_MAINTENANCE invisibles
            return roomRepository.searchExcludingStatuses(
                    null, null, null, null, null,
                    RoomStatus.DESACTIVEE, RoomStatus.EN_MAINTENANCE, pageable)
                    .map(this::toSummary);
        }
        // JOIN FETCH building pour éviter LazyInitializationException
        return roomRepository.findAllWithBuildingPaged(pageable).map(this::toSummary);
    }

    /**
     * Retourne le détail complet d'une salle (avec équipements).
     * <p>
     * RM-ROOM-06 — Visibilité selon le rôle :
     * <ul>
     *   <li>ETUDIANT / PROFESSEUR : DISPONIBLE et OCCUPEE → 200 OK</li>
     *   <li>ETUDIANT / PROFESSEUR : EN_MAINTENANCE ou DESACTIVEE → 404</li>
     *   <li>PERSONNEL / ADMIN     : tous statuts → 200 OK</li>
     * </ul>
     *
     * @param id       identifiant de la salle
     * @param userRole rôle Spring Security de l'utilisateur
     */
    public RoomDetailResponse findById(Long id, String userRole) {
        Room room = getOrThrow(id);
        // RM-ROOM-06 : EN_MAINTENANCE et DESACTIVEE → 404 pour Étudiant/Professeur
        // OCCUPEE reste visible (l'étudiant voit qu'une salle existe mais est prise)
        if (isRestricted(userRole) && RESTRICTED_STATUSES.contains(room.getStatus())) {
            throw new RoomNotFoundException(id);
        }
        return toDetail(room);
    }

    /**
     * Recherche multi-critères avec filtres optionnels et pagination.
     * <p>
     * RM-ROOM-06 — DESACTIVEE et EN_MAINTENANCE exclues pour Étudiant/Professeur.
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
        // RM-ROOM-06 : filtre DESACTIVEE ou EN_MAINTENANCE demandé → page vide
        if (isRestricted(userRole)) {
            // RM-ROOM-06 : filtre DESACTIVEE ou EN_MAINTENANCE demandé → page vide
            if (status != null && RESTRICTED_STATUSES.contains(status)) {
                return Page.empty(pageable);
            }
            return roomRepository
                    .searchExcludingStatuses(keyword, status, type, buildingId, minCapacity,
                            RoomStatus.DESACTIVEE, RoomStatus.EN_MAINTENANCE, pageable)
                    .map(this::toSummary);
        }
        return roomRepository
                .search(keyword, status, type, buildingId, minCapacity, pageable)
                .map(this::toSummary);
    }

    // =========================================================================
    // SC-40 — Salles disponibles (endpoint dédié)
    // =========================================================================

    public List<RoomSummaryResponse> findAvailable() {
        return roomRepository.findAvailable()
                .stream()
                .map(this::toSummary)
                .toList();
    }

    // =========================================================================
    // SC-50 — Statistiques d'occupation
    // =========================================================================

    public RoomStatsResponse getStats() {
        // JOIN FETCH building pour éviter LazyInitializationException
        List<Room> all = roomRepository.findAllWithBuilding();

        long total         = all.size();
        long disponible    = all.stream().filter(r -> r.getStatus() == RoomStatus.DISPONIBLE).count();
        long occupee       = all.stream().filter(r -> r.getStatus() == RoomStatus.OCCUPEE).count();
        long maintenance   = all.stream().filter(r -> r.getStatus() == RoomStatus.EN_MAINTENANCE).count();
        long desactivee    = all.stream().filter(r -> r.getStatus() == RoomStatus.DESACTIVEE).count();
        long actives       = total - desactivee;
        double taux        = actives > 0 ? Math.round((double) disponible / actives * 1000.0) / 10.0 : 0.0;

        // Stats par bâtiment
        Map<Long, List<Room>> parBatiment = all.stream()
                .collect(java.util.stream.Collectors.groupingBy(r -> r.getBuilding().getId()));

        List<RoomStatsResponse.BuildingStats> buildingStats = parBatiment.entrySet().stream()
                .map(entry -> {
                    List<Room> rooms = entry.getValue();
                    String name = rooms.get(0).getBuilding().getName();
                    return new RoomStatsResponse.BuildingStats(
                            entry.getKey(), name,
                            rooms.size(),
                            rooms.stream().filter(r -> r.getStatus() == RoomStatus.DISPONIBLE).count(),
                            rooms.stream().filter(r -> r.getStatus() == RoomStatus.OCCUPEE).count(),
                            rooms.stream().filter(r -> r.getStatus() == RoomStatus.EN_MAINTENANCE).count(),
                            rooms.stream().filter(r -> r.getStatus() == RoomStatus.DESACTIVEE).count()
                    );
                })
                .sorted(java.util.Comparator.comparing(RoomStatsResponse.BuildingStats::buildingName))
                .toList();

        return new RoomStatsResponse(total, disponible, occupee, maintenance,
                desactivee, taux, buildingStats);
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

        Room room = new Room();
        applyRequest(room, request, building);
        return toDetail(roomRepository.save(room));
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

        applyRequest(room, request, building);
        return toDetail(roomRepository.save(room));
    }

    // =========================================================================
    // BACKEND 3 — Suppression (soft delete — RM-ROOM-09)
    // =========================================================================

    /**
     * RM-ROOM-09 — Pas de suppression physique.
     * Désactiver la salle revient à la passer en DESACTIVEE.
     */
    @Transactional
    public void delete(Long id, String changedBy) {
        Room room = getOrThrow(id);
        StatusChangeRequest deactivate = new StatusChangeRequest(RoomStatus.DESACTIVEE,
                "Désactivation de la salle");
        changeStatus(id, deactivate, changedBy);
    }

    // =========================================================================
    // BACKEND 5 — Changement de statut avec historique et règles (RM-ROOM-04/05)
    // =========================================================================

    @Transactional
    public RoomDetailResponse changeStatus(Long roomId, StatusChangeRequest request,
                                           String changedBy) {
        Room room = getOrThrow(roomId);
        RoomStatus oldStatus = room.getStatus();
        RoomStatus newStatus = request.newStatus();

        // RM-ROOM-04 : OCCUPEE → EN_MAINTENANCE interdit
        if (oldStatus == RoomStatus.OCCUPEE && newStatus == RoomStatus.EN_MAINTENANCE) {
            throw new InvalidStatusTransitionException(oldStatus.name(), newStatus.name());
        }
        // RM-ROOM-05 : DESACTIVEE → OCCUPEE interdit
        if (oldStatus == RoomStatus.DESACTIVEE && newStatus == RoomStatus.OCCUPEE) {
            throw new InvalidStatusTransitionException(oldStatus.name(), newStatus.name());
        }
        // RM-ROOM-04 : OCCUPEE ne peut pas passer manuellement en autre chose
        // (sauf DISPONIBLE après fin réservation — géré automatiquement)
        if (oldStatus == RoomStatus.OCCUPEE && newStatus != RoomStatus.DISPONIBLE) {
            throw new InvalidStatusTransitionException(oldStatus.name(), newStatus.name());
        }

        RoomStatusHistory history = new RoomStatusHistory();
        history.setRoom(room);
        history.setOldStatus(oldStatus);
        history.setNewStatus(newStatus);
        history.setChangedBy(changedBy);
        history.setReason(request.reason());
        historyRepository.save(history);

        room.setStatus(newStatus);
        RoomDetailResponse result = toDetail(roomRepository.save(room));

        // RM-SEC-05 — Audit avec état avant/après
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
     * RM-ROOM-06 — Les étudiants et professeurs n'exportent pas les salles DESACTIVEE ni EN_MAINTENANCE.
     */
    public List<Room> findAllForExport(String userRole) {
        List<Room> rooms = roomRepository.findAllWithEquipmentsAndBuilding();
        if (isRestricted(userRole)) {
            return rooms.stream()
                    .filter(r -> !RESTRICTED_STATUSES.contains(r.getStatus()))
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

    private void applyRequest(Room room, RoomRequest req, Building building) {
        room.setRoomNumber(req.roomNumber());
        room.setName(req.name());
        room.setBuilding(building);
        room.setFloor(req.floor());
        room.setCapacity(req.capacity());
        room.setType(req.type());
        room.setDescription(req.description());
        if (req.status() != null) {
            room.setStatus(req.status());
        }
    }

    RoomSummaryResponse toSummary(Room r) {
        return new RoomSummaryResponse(
                r.getId(),
                r.getRoomNumber(),
                r.getName(),
                r.getBuilding().getName(),
                r.getBuilding().getId(),
                r.getFloor(),
                r.getCapacity(),
                r.getType(),
                r.getStatus(),
                r.getEquipments().size(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private RoomDetailResponse toDetail(Room r) {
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
                r.getStatus(),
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
