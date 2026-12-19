package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.ReportConflictException;
import com.smartcampus.smartcampus.exception.ReportNotFoundException;
import com.smartcampus.smartcampus.exception.RoomHasBookingsException;
import com.smartcampus.smartcampus.exception.RoomNotFoundException;
import com.smartcampus.smartcampus.exception.EquipmentNotFoundException;
import com.smartcampus.smartcampus.repository.EquipmentRepository;
import com.smartcampus.smartcampus.repository.ProblemReportRepository;
import com.smartcampus.smartcampus.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("ReportService — Sprint 4 SIGNAL")
class ReportServiceTest {

    @Mock private ProblemReportRepository reportRepository;
    @Mock private UserRepository          userRepository;
    @Mock private RoomService             roomService;
    @Mock private NotificationService     notificationService;
    @Mock private AuditService            auditService;
    @Mock private EquipmentRepository     equipmentRepository;

    private ReportService service;
    private Room room;
    private User etudiant;
    private User personnel;

    @BeforeEach
    void setUp() {
        service = new ReportService(reportRepository, userRepository, roomService, notificationService, auditService,
                equipmentRepository);
        room = new Room();
        room.setId(10L);
        room.setRoomNumber("A201");
        room.setStatus(RoomStatus.DISPONIBLE);
        etudiant  = user(1L, "etu@etu.univ.fr", "ETUDIANT");
        personnel = user(3L, "personnel.y@univ.fr", "PERSONNEL");
        when(roomService.getVisibleOrThrow(eq(10L), anyString())).thenReturn(room);
        when(reportRepository.save(any(ProblemReport.class))).thenAnswer(inv -> {
            ProblemReport p = inv.getArgument(0);
            if (p.getId() == null) p.setId(77L);
            return p;
        });
    }

    private User user(Long id, String email, String roleName) {
        Role role = new Role();
        role.setName(roleName);
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFirstName("Prénom");
        u.setLastName("Nom");
        u.setRole(role);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(u));
        return u;
    }

    private ProblemReport report(ReportStatus status) {
        ProblemReport p = new ProblemReport();
        p.setId(5L);
        p.setRoom(room);
        p.setReporter(etudiant);
        p.setCategory(ReportCategory.EQUIPEMENT);
        p.setDescription("Vidéoprojecteur en panne");
        p.setStatus(status);
        when(reportRepository.findById(5L)).thenReturn(Optional.of(p));
        return p;
    }

    private ReportRequest request() {
        return new ReportRequest(10L, ReportCategory.EQUIPEMENT, "Le vidéoprojecteur ne s'allume plus.");
    }

    @Test
    @DisplayName("RM-REP-01 : un étudiant signale un problème → OUVERT")
    void create_byStudent() {
        ReportResponse res = service.create(request(), etudiant.getEmail());
        assertThat(res.status()).isEqualTo(ReportStatus.OUVERT);
        assertThat(res.roomNumber()).isEqualTo("A201");
    }

    @Test
    @DisplayName("RM-REP-01 : le Personnel ne crée pas de signalement (403)")
    void create_byStaff_isDenied() {
        assertThatThrownBy(() -> service.create(request(), personnel.getEmail()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("RM-REP-02 : salle désactivée invisible → 404")
    void create_hiddenRoom_isNotFound() {
        when(roomService.getVisibleOrThrow(eq(10L), anyString())).thenThrow(new RoomNotFoundException(10L));
        assertThatThrownBy(() -> service.create(request(), etudiant.getEmail()))
                .isInstanceOf(RoomNotFoundException.class);
    }

    @Test
    @DisplayName("RM-REP-03 : doublon non résolu (même salle, même catégorie) → 409")
    void create_duplicate_isConflict() {
        when(reportRepository.existsByReporterIdAndRoomIdAndCategoryAndEquipmentIsNullAndStatusIn(eq(1L), eq(10L),
                eq(ReportCategory.EQUIPEMENT), anyCollection())).thenReturn(true);
        assertThatThrownBy(() -> service.create(request(), etudiant.getEmail()))
                .isInstanceOf(ReportConflictException.class);
    }

    @Test
    @DisplayName("RM-REP-04/05 : OUVERT → EN_COURS notifie l'auteur")
    void changeStatus_notifiesReporter() {
        ProblemReport p = report(ReportStatus.OUVERT);
        service.changeStatus(5L, new ReportStatusRequest(ReportStatus.EN_COURS, "Technicien prévenu"), personnel.getEmail());
        assertThat(p.getStatus()).isEqualTo(ReportStatus.EN_COURS);
        assertThat(p.getHandledBy()).isEqualTo(personnel.getEmail());
        verify(notificationService).notify(eq(etudiant), eq(NotificationType.REPORT_STATUS_CHANGED),
                anyString(), contains("Technicien prévenu"), eq("/mes-signalements"));
    }

    @Test
    @DisplayName("RM-REP-04 : RESOLU fixe la date de résolution")
    void changeStatus_resolved_setsResolvedAt() {
        ProblemReport p = report(ReportStatus.EN_COURS);
        service.changeStatus(5L, new ReportStatusRequest(ReportStatus.RESOLU, null), personnel.getEmail());
        assertThat(p.getResolvedAt()).isNotNull();
    }

    @Test
    @DisplayName("RM-REP-04 : un signalement résolu ne change plus → 409")
    void changeStatus_fromResolved_isConflict() {
        report(ReportStatus.RESOLU);
        assertThatThrownBy(() -> service.changeStatus(5L,
                new ReportStatusRequest(ReportStatus.EN_COURS, null), personnel.getEmail()))
                .isInstanceOf(ReportConflictException.class);
        verify(notificationService, never()).notify(any(), any(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("RM-REP-04 : retour EN_COURS → OUVERT interdit")
    void changeStatus_backwards_isConflict() {
        report(ReportStatus.EN_COURS);
        assertThatThrownBy(() -> service.changeStatus(5L,
                new ReportStatusRequest(ReportStatus.OUVERT, null), personnel.getEmail()))
                .isInstanceOf(ReportConflictException.class);
    }

    @Test
    @DisplayName("RM-REP-06 : mise en maintenance depuis le signalement → salle EN_MAINTENANCE, signalement EN_COURS")
    void maintenance_changesRoomAndReport() {
        ProblemReport p = report(ReportStatus.OUVERT);
        service.putRoomInMaintenance(5L, new ReportMaintenanceRequest(true), personnel.getEmail());

        ArgumentCaptor<StatusChangeRequest> req = ArgumentCaptor.forClass(StatusChangeRequest.class);
        verify(roomService).changeStatus(eq(10L), req.capture(), eq(personnel.getEmail()));
        assertThat(req.getValue().newStatus()).isEqualTo(RoomStatus.EN_MAINTENANCE);
        assertThat(req.getValue().cancellationConfirmed()).isTrue();
        assertThat(p.getStatus()).isEqualTo(ReportStatus.EN_COURS);
        assertThat(p.isMaintenanceRequested()).isTrue();
    }

    @Test
    @DisplayName("RM-REP-06 : réservations futures sans confirmation → 409, signalement inchangé")
    void maintenance_withoutConfirmation_propagatesConflict() {
        ProblemReport p = report(ReportStatus.OUVERT);
        when(roomService.changeStatus(eq(10L), any(), anyString()))
                .thenThrow(new RoomHasBookingsException("2 réservations à venir", 2));
        assertThatThrownBy(() -> service.putRoomInMaintenance(5L, new ReportMaintenanceRequest(false), personnel.getEmail()))
                .isInstanceOf(RoomHasBookingsException.class);
        assertThat(p.getStatus()).isEqualTo(ReportStatus.OUVERT);
        assertThat(p.isMaintenanceRequested()).isFalse();
    }

    @Test
    @DisplayName("RM-REP-06 : salle déjà en maintenance → pas de nouveau changement de statut")
    void maintenance_alreadyInMaintenance() {
        room.setStatus(RoomStatus.EN_MAINTENANCE);
        report(ReportStatus.OUVERT);
        service.putRoomInMaintenance(5L, null, personnel.getEmail());
        verify(roomService, never()).changeStatus(anyLong(), any(), anyString());
    }

    @Test
    @DisplayName("Un autre étudiant ne voit pas le signalement → 404")
    void findById_otherStudent_isNotFound() {
        report(ReportStatus.OUVERT);
        assertThatThrownBy(() -> service.findById(5L, "autre@etu.univ.fr", false))
                .isInstanceOf(ReportNotFoundException.class);
        assertThat(service.findById(5L, "personnel.y@univ.fr", true).id()).isEqualTo(5L);
    }

    // ── RM-REP-07/08/09 — Signalement ciblé sur un équipement ───────────────

    private Equipment equipment(Long id, Room owner, boolean functional) {
        Equipment e = new Equipment();
        e.setId(id);
        e.setName("Vidéoprojecteur");
        e.setType("PROJECTEUR");
        e.setQuantity(1);
        e.setFunctional(functional);
        e.setRoom(owner);
        when(equipmentRepository.findById(id)).thenReturn(Optional.of(e));
        return e;
    }

    @Test
    @DisplayName("RM-REP-07 : signalement sur un équipement de la salle → lien et nom gardés")
    void create_withEquipment() {
        equipment(20L, room, true);
        ReportResponse res = service.create(new ReportRequest(10L, ReportCategory.EQUIPEMENT,
                "Le vidéoprojecteur ne s'allume plus.", 20L), etudiant.getEmail());
        assertThat(res.equipmentId()).isEqualTo(20L);
        assertThat(res.equipmentName()).isEqualTo("Vidéoprojecteur");
        assertThat(res.equipmentFunctional()).isTrue();
        assertThat(res.equipmentMarkedBroken()).isFalse();
    }

    @Test
    @DisplayName("RM-REP-07 : équipement d'une autre salle → 404")
    void create_equipmentOfOtherRoom_isNotFound() {
        Room other = new Room();
        other.setId(99L);
        equipment(21L, other, true);
        assertThatThrownBy(() -> service.create(new ReportRequest(10L, ReportCategory.EQUIPEMENT,
                "Le vidéoprojecteur ne s'allume plus.", 21L), etudiant.getEmail()))
                .isInstanceOf(EquipmentNotFoundException.class);
        verify(reportRepository, never()).save(any());
    }

    @Test
    @DisplayName("RM-REP-03 : doublon sur le même équipement → 409")
    void create_duplicateOnEquipment_isConflict() {
        equipment(20L, room, true);
        when(reportRepository.existsByReporterIdAndEquipmentIdAndStatusIn(eq(1L), eq(20L), anyCollection()))
                .thenReturn(true);
        assertThatThrownBy(() -> service.create(new ReportRequest(10L, ReportCategory.EQUIPEMENT,
                "Le vidéoprojecteur ne s'allume plus.", 20L), etudiant.getEmail()))
                .isInstanceOf(ReportConflictException.class);
    }

    @Test
    @DisplayName("RM-REP-08 : marquer l'équipement en panne → hors service, salle intacte, EN_COURS")
    void markEquipmentOutOfOrder_ok() {
        Equipment e = equipment(20L, room, true);
        ProblemReport p = report(ReportStatus.OUVERT);
        p.setEquipment(e);
        p.setEquipmentName(e.getName());

        ReportResponse res = service.markEquipmentOutOfOrder(5L, personnel.getEmail());

        assertThat(e.isFunctional()).isFalse();
        assertThat(p.isEquipmentMarkedBroken()).isTrue();
        assertThat(p.getStatus()).isEqualTo(ReportStatus.EN_COURS);
        assertThat(res.equipmentFunctional()).isFalse();
        assertThat(room.getStatus()).isEqualTo(RoomStatus.DISPONIBLE);
        verify(roomService, never()).changeStatus(anyLong(), any(), anyString());
        verify(equipmentRepository).save(e);
        verify(auditService).log(eq("EQUIPMENT_OUT_OF_ORDER"), eq(personnel.getEmail()), anyString(),
                eq(AuditLog.SUCCESS), anyString(), anyString());
    }

    @Test
    @DisplayName("RM-REP-08 : sans équipement, équipement déjà hors service ou signalement résolu → 409")
    void markEquipmentOutOfOrder_conflicts() {
        ProblemReport p = report(ReportStatus.OUVERT);
        assertThatThrownBy(() -> service.markEquipmentOutOfOrder(5L, personnel.getEmail()))
                .isInstanceOf(ReportConflictException.class).hasMessageContaining("aucun équipement");

        p.setEquipment(equipment(20L, room, false));
        assertThatThrownBy(() -> service.markEquipmentOutOfOrder(5L, personnel.getEmail()))
                .isInstanceOf(ReportConflictException.class).hasMessageContaining("déjà hors service");

        p.getEquipment().setFunctional(true);
        p.setStatus(ReportStatus.RESOLU);
        assertThatThrownBy(() -> service.markEquipmentOutOfOrder(5L, personnel.getEmail()))
                .isInstanceOf(ReportConflictException.class).hasMessageContaining("déjà résolu");
    }

    @Test
    @DisplayName("RM-REP-09 : résolution → l'équipement repasse en service")
    void resolve_restoresEquipment() {
        Equipment e = equipment(20L, room, false);
        ProblemReport p = report(ReportStatus.EN_COURS);
        p.setEquipment(e);
        p.setEquipmentMarkedBroken(true);
        when(reportRepository.findByEquipmentIdAndStatusInAndIdNotOrderByCreatedAtAsc(eq(20L), anyCollection(), eq(5L)))
                .thenReturn(List.of());

        service.changeStatus(5L, new ReportStatusRequest(ReportStatus.RESOLU, "Lampe changée"), personnel.getEmail());

        assertThat(e.isFunctional()).isTrue();
        assertThat(p.isEquipmentMarkedBroken()).isFalse();
    }

    @Test
    @DisplayName("RM-REP-09 : un autre signalement non résolu sur l'équipement reprend la mise en panne")
    void resolve_withOtherOpenReport_keepsEquipmentBroken() {
        Equipment e = equipment(20L, room, false);
        ProblemReport p = report(ReportStatus.EN_COURS);
        p.setEquipment(e);
        p.setEquipmentMarkedBroken(true);
        ProblemReport other = new ProblemReport();
        other.setId(6L);
        other.setEquipment(e);
        when(reportRepository.findByEquipmentIdAndStatusInAndIdNotOrderByCreatedAtAsc(eq(20L), anyCollection(), eq(5L)))
                .thenReturn(List.of(other));

        service.changeStatus(5L, new ReportStatusRequest(ReportStatus.RESOLU, null), personnel.getEmail());

        assertThat(e.isFunctional()).isFalse();
        assertThat(other.isEquipmentMarkedBroken()).isTrue();
        assertThat(p.isEquipmentMarkedBroken()).isFalse();
    }

    @Test
    @DisplayName("RM-REP-09 : un signalement qui n'a pas mis l'équipement en panne ne le remet pas en service")
    void resolve_withoutMark_leavesEquipmentAlone() {
        Equipment e = equipment(20L, room, false);
        ProblemReport p = report(ReportStatus.OUVERT);
        p.setEquipment(e);

        service.changeStatus(5L, new ReportStatusRequest(ReportStatus.RESOLU, null), personnel.getEmail());

        assertThat(e.isFunctional()).isFalse();
        verify(equipmentRepository, never()).save(any());
    }
}
