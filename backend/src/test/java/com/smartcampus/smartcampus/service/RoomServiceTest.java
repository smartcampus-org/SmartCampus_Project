package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.*;
import com.smartcampus.smartcampus.repository.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * BACKEND 8 — Tests unitaires du service des salles.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RoomService — Tests unitaires")
class RoomServiceTest {

    @Mock private RoomRepository              roomRepository;
    @Mock private BuildingRepository          buildingRepository;
    @Mock private RoomStatusHistoryRepository historyRepository;
    @Mock private BuildingService             buildingService;
    @Mock private AuditService                auditService;
    @Mock private BookingRepository           bookingRepository;
    @Mock private BookingService              bookingService;

    @InjectMocks
    private RoomService roomService;

    private Building building;
    private Room     room;

    @BeforeEach
    void setUp() {
        building = new Building();
        building.setId(1L);
        building.setName("Bâtiment A");
        building.setAddress("Aile nord");
        building.setFloors(3);
        building.setRooms(new ArrayList<>());

        room = new Room();
        room.setId(1L);
        room.setRoomNumber("A101");
        room.setName("Amphithéâtre");
        room.setBuilding(building);
        room.setFloor(0);
        room.setCapacity(200);
        room.setType(RoomType.AMPHITHEATRE);
        room.setStatus(RoomStatus.DISPONIBLE);
        room.setEquipments(new ArrayList<>());
        room.setStatusHistory(new ArrayList<>());

        LocalDateTime now = LocalDateTime.now();
        room.setCreatedAt(now);
        room.setUpdatedAt(now);
    }

    // =========================================================================
    // findById
    // =========================================================================

    @Test
    @DisplayName("findById : salle existante → retourne le détail")
    void findById_existing_returnsDetail() {
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        RoomDetailResponse response = roomService.findById(1L, "ROLE_ADMIN");

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.roomNumber()).isEqualTo("A101");
        assertThat(response.status()).isEqualTo(RoomStatus.DISPONIBLE);
    }

    @Test
    @DisplayName("findById : salle inexistante → RoomNotFoundException")
    void findById_notFound_throwsException() {
        when(roomRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> roomService.findById(99L, "ROLE_ADMIN"))
                .isInstanceOf(RoomNotFoundException.class)
                .hasMessageContaining("99");
    }

    // =========================================================================
    // create
    // =========================================================================

    @Test
    @DisplayName("create : données valides → salle créée")
    void create_validRequest_returnsDetail() {
        RoomRequest request = new RoomRequest(
                "A102", "Salle de cours",
                1L, 1, 40,
                RoomType.SALLE_COURS, RoomStatus.DISPONIBLE,
                "Description test");

        when(buildingRepository.findById(1L)).thenReturn(Optional.of(building));
        when(roomRepository.existsByRoomNumberAndBuildingId("A102", 1L)).thenReturn(false);
        when(roomRepository.save(any(Room.class))).thenAnswer(inv -> {
            Room r = inv.getArgument(0);
            r.setId(2L);
            LocalDateTime now = LocalDateTime.now();
            r.setCreatedAt(now);
            r.setUpdatedAt(now);
            return r;
        });
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        RoomDetailResponse response = roomService.create(request);

        assertThat(response).isNotNull();
        assertThat(response.roomNumber()).isEqualTo("A102");
        assertThat(response.type()).isEqualTo(RoomType.SALLE_COURS);
        verify(roomRepository).save(any(Room.class));
    }

    @Test
    @DisplayName("create : numéro de salle déjà pris → RoomNumberAlreadyExistsException")
    void create_duplicateNumber_throwsException() {
        RoomRequest request = new RoomRequest(
                "A101", null, 1L, 0, 40,
                RoomType.SALLE_COURS, null, null);

        when(buildingRepository.findById(1L)).thenReturn(Optional.of(building));
        when(roomRepository.existsByRoomNumberAndBuildingId("A101", 1L)).thenReturn(true);

        assertThatThrownBy(() -> roomService.create(request))
                .isInstanceOf(RoomNumberAlreadyExistsException.class);

        verify(roomRepository, never()).save(any());
    }

    @Test
    @DisplayName("create : bâtiment inexistant → BuildingNotFoundException")
    void create_buildingNotFound_throwsException() {
        RoomRequest request = new RoomRequest(
                "A102", null, 99L, 0, 40,
                RoomType.SALLE_COURS, null, null);

        when(buildingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> roomService.create(request))
                .isInstanceOf(BuildingNotFoundException.class)
                .hasMessageContaining("99");
    }

    // =========================================================================
    // update
    // =========================================================================

    @Test
    @DisplayName("update : données valides → salle mise à jour")
    void update_validRequest_returnsUpdated() {
        RoomRequest request = new RoomRequest(
                "A101", "Nouveau nom",
                1L, 0, 300,
                RoomType.AMPHITHEATRE, RoomStatus.DISPONIBLE, null);

        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(buildingRepository.findById(1L)).thenReturn(Optional.of(building));
        // Numéro et bâtiment inchangés : l'unicité n'est pas revérifiée (pas de stub inutile).
        when(roomRepository.save(any(Room.class))).thenReturn(room);
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        RoomDetailResponse response = roomService.update(1L, request);
        verify(roomRepository, never()).existsByRoomNumberAndBuildingId(anyString(), anyLong());

        assertThat(response).isNotNull();
        verify(roomRepository).save(any(Room.class));
    }

    // =========================================================================
    // delete
    // =========================================================================

    @Test
    @DisplayName("delete : salle existante → soft delete vers DESACTIVEE (pas de suppression physique)")
    void delete_existing_deletesRoom() {
        room.setStatus(RoomStatus.DISPONIBLE);
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(historyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(roomRepository.save(any(Room.class))).thenReturn(room);
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        roomService.delete(1L, "admin@smartcampus.ma");

        verify(roomRepository, never()).deleteById(anyLong());
        verify(roomRepository).save(any(Room.class));
    }

    @Test
    @DisplayName("delete : salle inexistante → RoomNotFoundException")
    void delete_notFound_throwsException() {
        when(roomRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> roomService.delete(99L, "admin@smartcampus.ma"))
                .isInstanceOf(RoomNotFoundException.class);
    }

    // =========================================================================
    // changeStatus
    // =========================================================================

    @Test
    @DisplayName("changeStatus : statut valide → historique enregistré + statut mis à jour")
    void changeStatus_valid_updatesStatusAndLogsHistory() {
        StatusChangeRequest request = new StatusChangeRequest(
                RoomStatus.EN_MAINTENANCE, "Travaux de rénovation");

        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(historyRepository.save(any(RoomStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));
        when(roomRepository.save(any(Room.class))).thenReturn(room);
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        RoomDetailResponse response = roomService.changeStatus(1L, request, "admin@smartcampus.ma");

        assertThat(response).isNotNull();
        verify(historyRepository).save(argThat(h ->
                h.getOldStatus() == RoomStatus.DISPONIBLE
                && h.getNewStatus() == RoomStatus.EN_MAINTENANCE
                && "admin@smartcampus.ma".equals(h.getChangedBy())
                && "Travaux de rénovation".equals(h.getReason())
        ));
        verify(roomRepository).save(any(Room.class));
    }

    // =========================================================================
    // search (délégation au repository)
    // =========================================================================

    @Test
    @DisplayName("search : retourne la page du repository")
    void search_delegatesToRepository() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Room> page = new PageImpl<>(List.of(room));
        when(roomRepository.search(isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(false), isNull(), any(LocalDateTime.class), eq(pageable))).thenReturn(page);

        Page<RoomSummaryResponse> result = roomService.search(null, null, null, null, null, pageable, "ROLE_ADMIN");

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).roomNumber()).isEqualTo("A101");
    }

    // =========================================================================
    // SC-21 — Salle DESACTIVEE invisible pour l'étudiant
    // =========================================================================

    @Test
    @DisplayName("SC-21 : findById salle DESACTIVEE + rôle ETUDIANT → RoomNotFoundException")
    void findById_DESACTIVEESalle_etudiant_throwsNotFound() {
        room.setStatus(RoomStatus.DESACTIVEE);
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));

        assertThatThrownBy(() -> roomService.findById(1L, "ROLE_ETUDIANT"))
                .isInstanceOf(RoomNotFoundException.class);
    }

    @Test
    @DisplayName("SC-21 : findById salle DESACTIVEE + rôle ADMIN → retourne le détail")
    void findById_DESACTIVEESalle_admin_returnsDetail() {
        room.setStatus(RoomStatus.DESACTIVEE);
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        RoomDetailResponse response = roomService.findById(1L, "ROLE_ADMIN");

        assertThat(response).isNotNull();
        assertThat(response.status()).isEqualTo(RoomStatus.DESACTIVEE);
    }

    // =========================================================================
    // RM-ROOM-04/05 — Règles de transitions de statut
    // =========================================================================

    @Test
    @DisplayName("D1 : réservation en cours → mise en maintenance refusée (RoomHasBookingsException)")
    void changeStatus_ongoingBooking_toMaintenance_throws() {
        StatusChangeRequest request = new StatusChangeRequest(RoomStatus.EN_MAINTENANCE, "test");
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(bookingRepository.existsOngoingConfirmed(eq(1L), any(LocalDateTime.class))).thenReturn(true);

        assertThatThrownBy(() -> roomService.changeStatus(1L, request, "personnel@smartcampus.ma"))
                .isInstanceOf(RoomHasBookingsException.class);
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("D1 : réservations futures sans confirmation → 409, rien n'est annulé")
    void changeStatus_futureBookings_withoutConfirmation_throws() {
        StatusChangeRequest request = new StatusChangeRequest(RoomStatus.DESACTIVEE, "test");
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(bookingRepository.findFutureActiveByRoom(eq(1L), any(LocalDateTime.class)))
                .thenReturn(List.of(new Booking()));

        assertThatThrownBy(() -> roomService.changeStatus(1L, request, "personnel@smartcampus.ma"))
                .isInstanceOf(RoomHasBookingsException.class)
                .satisfies(ex -> assertThat(((RoomHasBookingsException) ex).getFutureBookings()).isEqualTo(1));
        verify(bookingService, never()).cancelForRoomUnavailability(any(), any(), any(), any());
    }

    @Test
    @DisplayName("D1 : réservations futures avec confirmation → annulées puis statut changé")
    void changeStatus_futureBookings_withConfirmation_cancelsThem() {
        StatusChangeRequest request = new StatusChangeRequest(RoomStatus.EN_MAINTENANCE, "Travaux", true);
        List<Booking> future = List.of(new Booking());
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(bookingRepository.findFutureActiveByRoom(eq(1L), any(LocalDateTime.class))).thenReturn(future);
        when(historyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(roomRepository.save(any(Room.class))).thenReturn(room);
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        roomService.changeStatus(1L, request, "personnel@smartcampus.ma");

        verify(bookingService).cancelForRoomUnavailability(room, future, RoomStatus.EN_MAINTENANCE,
                "personnel@smartcampus.ma");
        assertThat(room.getStatus()).isEqualTo(RoomStatus.EN_MAINTENANCE);
    }

    @Test
    @DisplayName("D1 : changer vers le statut actuel → InvalidStatusTransitionException")
    void changeStatus_sameStatus_throws() {
        StatusChangeRequest request = new StatusChangeRequest(RoomStatus.DISPONIBLE, "rien");
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));

        assertThatThrownBy(() -> roomService.changeStatus(1L, request, "personnel@smartcampus.ma"))
                .isInstanceOf(InvalidStatusTransitionException.class);
    }

    @Test
    @DisplayName("D1 : DISPONIBLE → OCCUPEE saisi à la main → InvalidStatusTransitionException")
    void changeStatus_toOccupee_throws() {
        StatusChangeRequest request = new StatusChangeRequest(RoomStatus.OCCUPEE, "test");
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));

        assertThatThrownBy(() -> roomService.changeStatus(1L, request, "personnel@smartcampus.ma"))
                .isInstanceOf(InvalidStatusTransitionException.class);
    }

    @Test
    @DisplayName("RM-ROOM-05 : DESACTIVEE → OCCUPEE → InvalidStatusTransitionException")
    void changeStatus_desactiveeToOccupee_throwsException() {
        room.setStatus(RoomStatus.DESACTIVEE);
        StatusChangeRequest request = new StatusChangeRequest(RoomStatus.OCCUPEE, "test");
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));

        assertThatThrownBy(() -> roomService.changeStatus(1L, request, "admin@smartcampus.ma"))
                .isInstanceOf(com.smartcampus.smartcampus.exception.InvalidStatusTransitionException.class);
    }

    @Test
    @DisplayName("RM-ROOM-03 : DISPONIBLE → EN_MAINTENANCE → OK")
    void changeStatus_disponibleToMaintenance_ok() {
        room.setStatus(RoomStatus.DISPONIBLE);
        StatusChangeRequest request = new StatusChangeRequest(RoomStatus.EN_MAINTENANCE, "Travaux");
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(historyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(roomRepository.save(any(Room.class))).thenReturn(room);
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        RoomDetailResponse response = roomService.changeStatus(1L, request, "admin@smartcampus.ma");
        assertThat(response).isNotNull();
    }

    @Test
    @DisplayName("RM-ROOM-09 : soft delete → statut DESACTIVEE")
    void delete_softDelete_setsDesactivee() {
        room.setStatus(RoomStatus.DISPONIBLE);
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(historyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(roomRepository.save(any(Room.class))).thenReturn(room);
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        roomService.delete(1L, "admin@smartcampus.ma");

        verify(roomRepository, never()).deleteById(anyLong());
        verify(historyRepository).save(argThat(h -> h.getNewStatus() == RoomStatus.DESACTIVEE));
    }

    // =========================================================================
    // D1 / D10 — Statut affiché et visibilité pour Étudiant/Professeur
    // =========================================================================

    @Test
    @DisplayName("D1 : salle en service avec réservation confirmée en cours → affichée OCCUPEE")
    void findById_ongoingBooking_showsOccupee() {
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(bookingRepository.findOccupiedRoomIds(any(LocalDateTime.class))).thenReturn(List.of(1L));
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        RoomDetailResponse response = roomService.findById(1L, "ROLE_ETUDIANT");

        assertThat(response.status()).isEqualTo(RoomStatus.OCCUPEE);
        assertThat(room.getStatus()).isEqualTo(RoomStatus.DISPONIBLE); // jamais enregistré
    }

    @Test
    @DisplayName("D1 : salle en service sans réservation en cours → affichée DISPONIBLE")
    void findById_noOngoingBooking_showsDisponible() {
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        RoomDetailResponse response = roomService.findById(1L, "ROLE_PROFESSEUR");

        assertThat(response.status()).isEqualTo(RoomStatus.DISPONIBLE);
    }

    @Test
    @DisplayName("D10 : salle EN_MAINTENANCE + rôle ETUDIANT → visible (non réservable)")
    void findById_maintenance_etudiant_visible() {
        room.setStatus(RoomStatus.EN_MAINTENANCE);
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
        when(buildingService.toResponse(building))
                .thenReturn(new BuildingResponse(1L, "Bâtiment A", "Aile nord", 3, 0));

        RoomDetailResponse response = roomService.findById(1L, "ROLE_ETUDIANT");

        assertThat(response.status()).isEqualTo(RoomStatus.EN_MAINTENANCE);
    }

    @Test
    @DisplayName("D10 : salle DESACTIVEE + rôle PROFESSEUR → 404")
    void findById_desactivee_professeur_404() {
        room.setStatus(RoomStatus.DESACTIVEE);
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));

        assertThatThrownBy(() -> roomService.findById(1L, "ROLE_PROFESSEUR"))
                .isInstanceOf(RoomNotFoundException.class);
    }
}
