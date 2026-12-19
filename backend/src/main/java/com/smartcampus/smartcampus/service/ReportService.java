package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.EquipmentNotFoundException;
import com.smartcampus.smartcampus.exception.ReportConflictException;
import com.smartcampus.smartcampus.exception.ReportNotFoundException;
import com.smartcampus.smartcampus.exception.UserNotFoundException;
import com.smartcampus.smartcampus.repository.EquipmentRepository;
import com.smartcampus.smartcampus.repository.ProblemReportRepository;
import com.smartcampus.smartcampus.repository.UserRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Sprint 4 — SIGNAL — Signalement de problèmes dans les salles.
 * <ul>
 *   <li>RM-REP-01 : seuls l'Étudiant et le Professeur signalent ; seul le Personnel traite.</li>
 *   <li>RM-REP-02 : catégorie + description (10 à 1000 caractères) ; la salle doit être visible
 *       pour l'auteur (une salle DESACTIVEE → 404).</li>
 *   <li>RM-REP-03 : un même auteur ne peut pas avoir deux signalements non résolus pour la même
 *       salle et la même catégorie → 409.</li>
 *   <li>RM-REP-04 : OUVERT → EN_COURS → RESOLU (OUVERT → RESOLU permis) ; RESOLU est définitif → 409.</li>
 *   <li>RM-REP-05 : chaque changement de statut notifie l'auteur (cloche + email) et est journalisé.</li>
 *   <li>RM-REP-06 : le Personnel peut mettre la salle en maintenance depuis un signalement ; les règles
 *       D1 s'appliquent (réservation en cours → 409, réservations futures → confirmation).</li>
 *   <li>RM-REP-07 : un signalement peut viser un équipement précis de la salle (facultatif) ;
 *       un équipement d'une autre salle → 404.</li>
 *   <li>RM-REP-08 : le Personnel peut marquer cet équipement « en panne » sans bloquer la salle.</li>
 *   <li>RM-REP-09 : à la résolution, l'équipement repasse en service, sauf si un autre signalement
 *       non résolu le concerne encore (il reprend alors la mise en panne).</li>
 * </ul>
 */
@Service
public class ReportService {

    static final Set<ReportStatus> UNRESOLVED = EnumSet.of(ReportStatus.OUVERT, ReportStatus.EN_COURS);

    private final ProblemReportRepository reportRepository;
    private final UserRepository          userRepository;
    private final RoomService             roomService;
    private final NotificationService     notificationService;
    private final AuditService            auditService;
    private final EquipmentRepository     equipmentRepository;

    public ReportService(ProblemReportRepository reportRepository,
                         UserRepository userRepository,
                         RoomService roomService,
                         NotificationService notificationService,
                         AuditService auditService,
                         EquipmentRepository equipmentRepository) {
        this.equipmentRepository = equipmentRepository;
        this.reportRepository    = reportRepository;
        this.userRepository      = userRepository;
        this.roomService         = roomService;
        this.notificationService = notificationService;
        this.auditService        = auditService;
    }

    // ── Étudiant / Professeur ────────────────────────────────────────────────

    /** RM-REP-01/02/03 — Crée un signalement OUVERT. */
    @Transactional
    public ReportResponse create(ReportRequest request, String email) {
        User reporter = userRepository.findByEmail(email).orElseThrow(() -> new UserNotFoundException(email));
        String role = reporter.getRole().getName();
        if (!"ETUDIANT".equals(role) && !"PROFESSEUR".equals(role)) {
            throw new AccessDeniedException("Seuls les étudiants et les professeurs signalent un problème.");
        }

        Room room = roomService.getVisibleOrThrow(request.roomId(), role);

        Equipment equipment = null;
        if (request.equipmentId() != null) {
            equipment = equipmentRepository.findById(request.equipmentId())
                    .filter(e -> e.getRoom() != null && e.getRoom().getId().equals(room.getId()))
                    .orElseThrow(() -> new EquipmentNotFoundException(request.equipmentId()));
            if (reportRepository.existsByReporterIdAndEquipmentIdAndStatusIn(
                    reporter.getId(), equipment.getId(), UNRESOLVED)) {
                throw new ReportConflictException("Vous avez déjà un signalement en cours de traitement pour l'équipement « "
                        + equipment.getName() + " ».");
            }
        } else if (reportRepository.existsByReporterIdAndRoomIdAndCategoryAndEquipmentIsNullAndStatusIn(
                reporter.getId(), room.getId(), request.category(), UNRESOLVED)) {
            throw new ReportConflictException("Vous avez déjà un signalement « " + request.category()
                    + " » en cours de traitement pour cette salle.");
        }

        ProblemReport report = new ProblemReport();
        report.setRoom(room);
        report.setEquipment(equipment);
        report.setEquipmentName(equipment != null ? equipment.getName() : null);
        report.setReporter(reporter);
        report.setCategory(request.category());
        report.setDescription(request.description().trim());
        report.setStatus(ReportStatus.OUVERT);
        report.setCreatedAt(LocalDateTime.now());
        ProblemReport saved = reportRepository.save(report);

        auditService.log("REPORT_CREATED", email,
                "Signalement #" + saved.getId() + " (" + request.category() + ") salle " + room.getRoomNumber()
                        + (equipment != null ? " — équipement « " + equipment.getName() + " »" : ""),
                AuditLog.SUCCESS);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<ReportResponse> findMine(String email, Pageable pageable) {
        return reportRepository.findByReporterEmail(email, pageable).map(this::toResponse);
    }

    /** Détail : l'auteur ou le Personnel (sinon 404, on ne révèle pas l'existence). */
    @Transactional(readOnly = true)
    public ReportResponse findById(Long id, String email, boolean staff) {
        ProblemReport report = getOrThrow(id);
        if (!staff && !report.getReporter().getEmail().equals(email)) {
            throw new ReportNotFoundException(id);
        }
        return toResponse(report);
    }

    // ── Personnel ────────────────────────────────────────────────────────────

    /** Vue du Personnel ; sans filtre de statut : signalements non résolus. */
    @Transactional(readOnly = true)
    public Page<ReportResponse> findForStaff(ReportStatus status, Long roomId, Pageable pageable) {
        Set<ReportStatus> statuses = status != null ? EnumSet.of(status) : UNRESOLVED;
        return reportRepository.findForStaff(statuses, roomId, pageable).map(this::toResponse);
    }

    /** RM-REP-04/05 — Fait avancer le signalement et notifie l'auteur. */
    @Transactional
    public ReportResponse changeStatus(Long id, ReportStatusRequest request, String staffEmail) {
        ProblemReport report = getOrThrow(id);
        ReportStatus old = report.getStatus();
        ReportStatus target = request.status();

        if (!old.canMoveTo(target)) {
            throw new ReportConflictException(old == ReportStatus.RESOLU
                    ? "Ce signalement est déjà résolu."
                    : "Transition interdite : " + old + " → " + target + ".");
        }

        String comment = request.comment() != null && !request.comment().isBlank()
                ? request.comment().trim() : null;
        applyStatus(report, target, comment, staffEmail);
        return toResponse(report);
    }

    /**
     * RM-REP-06 — Met la salle du signalement en maintenance (règles D1 de {@link RoomService#changeStatus})
     * puis passe le signalement EN_COURS s'il était OUVERT.
     */
    @Transactional
    public ReportResponse putRoomInMaintenance(Long id, ReportMaintenanceRequest request, String staffEmail) {
        ProblemReport report = getOrThrow(id);
        if (report.getStatus() == ReportStatus.RESOLU) {
            throw new ReportConflictException("Ce signalement est déjà résolu.");
        }

        Room room = report.getRoom();
        if (room.getStatus() != RoomStatus.EN_MAINTENANCE) {
            boolean confirm = request != null && request.cancellationConfirmed();
            roomService.changeStatus(room.getId(), new StatusChangeRequest(RoomStatus.EN_MAINTENANCE,
                    "Signalement #" + report.getId() + " : " + report.getCategory(), confirm), staffEmail);
        }

        report.setMaintenanceRequested(true);
        if (report.getStatus() == ReportStatus.OUVERT) {
            applyStatus(report, ReportStatus.EN_COURS,
                    "La salle a été mise en maintenance pour traiter le problème.", staffEmail);
        } else {
            report.setHandledBy(staffEmail);
            reportRepository.save(report);
        }
        return toResponse(report);
    }

    /**
     * RM-REP-08 — Marque l'équipement visé « en panne » (functional=false) sans toucher au statut de la salle,
     * puis passe le signalement EN_COURS s'il était OUVERT.
     * 409 : signalement résolu, sans équipement, ou équipement déjà hors service.
     */
    @Transactional
    public ReportResponse markEquipmentOutOfOrder(Long id, String staffEmail) {
        ProblemReport report = getOrThrow(id);
        if (report.getStatus() == ReportStatus.RESOLU) {
            throw new ReportConflictException("Ce signalement est déjà résolu.");
        }
        Equipment equipment = report.getEquipment();
        if (equipment == null) {
            throw new ReportConflictException("Ce signalement ne vise aucun équipement précis.");
        }
        if (!equipment.isFunctional()) {
            throw new ReportConflictException("L'équipement « " + equipment.getName() + " » est déjà hors service.");
        }

        equipment.setFunctional(false);
        equipmentRepository.save(equipment);
        report.setEquipmentMarkedBroken(true);

        auditService.log("EQUIPMENT_OUT_OF_ORDER", staffEmail,
                "Équipement #" + equipment.getId() + " « " + equipment.getName() + " » salle "
                        + report.getRoom().getRoomNumber() + " (signalement #" + report.getId() + ")",
                AuditLog.SUCCESS, "functional=true", "functional=false");

        if (report.getStatus() == ReportStatus.OUVERT) {
            applyStatus(report, ReportStatus.EN_COURS,
                    "L'équipement « " + equipment.getName() + " » a été marqué en panne. La salle reste réservable.",
                    staffEmail);
        } else {
            report.setHandledBy(staffEmail);
            reportRepository.save(report);
        }
        return toResponse(report);
    }

    // ── Interne ──────────────────────────────────────────────────────────────

    /**
     * RM-REP-09 — À la résolution d'un signalement qui avait mis son équipement en panne :
     * un autre signalement non résolu sur le même équipement reprend la mise en panne,
     * sinon l'équipement repasse en service.
     */
    private void releaseEquipment(ProblemReport report, String staffEmail) {
        Equipment equipment = report.getEquipment();
        if (!report.isEquipmentMarkedBroken() || equipment == null) return;
        report.setEquipmentMarkedBroken(false);

        List<ProblemReport> others = reportRepository.findByEquipmentIdAndStatusInAndIdNotOrderByCreatedAtAsc(
                equipment.getId(), UNRESOLVED, report.getId());
        if (!others.isEmpty()) {
            ProblemReport heir = others.get(0);
            heir.setEquipmentMarkedBroken(true);
            reportRepository.save(heir);
            return;
        }

        if (!equipment.isFunctional()) {
            equipment.setFunctional(true);
            equipmentRepository.save(equipment);
            auditService.log("EQUIPMENT_BACK_IN_SERVICE", staffEmail,
                    "Équipement #" + equipment.getId() + " « " + equipment.getName() + " » salle "
                            + report.getRoom().getRoomNumber() + " (signalement #" + report.getId() + " résolu)",
                    AuditLog.SUCCESS, "functional=false", "functional=true");
        }
    }

    private void applyStatus(ProblemReport report, ReportStatus target, String comment, String staffEmail) {
        ReportStatus old = report.getStatus();
        report.setStatus(target);
        report.setHandledBy(staffEmail);
        if (comment != null) report.setStaffComment(comment);
        if (target == ReportStatus.RESOLU) {
            report.setResolvedAt(LocalDateTime.now());
            releaseEquipment(report, staffEmail);
        }
        reportRepository.save(report);

        auditService.log("REPORT_STATUS_CHANGE", staffEmail,
                "Signalement #" + report.getId() + " salle " + report.getRoom().getRoomNumber(),
                AuditLog.SUCCESS, "status=" + old, "status=" + target);

        notificationService.notify(report.getReporter(), NotificationType.REPORT_STATUS_CHANGED,
                "Votre signalement est " + label(target),
                "Votre signalement « " + report.getCategory() + " » pour la salle "
                        + report.getRoom().getRoomNumber() + " est maintenant " + label(target) + "."
                        + (comment != null ? "\nCommentaire du Personnel : " + comment : ""),
                "/mes-signalements");
    }

    static String label(ReportStatus s) {
        return switch (s) {
            case OUVERT   -> "ouvert";
            case EN_COURS -> "en cours de traitement";
            case RESOLU   -> "résolu";
        };
    }

    private ProblemReport getOrThrow(Long id) {
        return reportRepository.findById(id).orElseThrow(() -> new ReportNotFoundException(id));
    }

    private ReportResponse toResponse(ProblemReport p) {
        Room r = p.getRoom();
        User u = p.getReporter();
        Equipment eq = p.getEquipment();
        RoomStatus roomStatus = r.getStatus() == RoomStatus.OCCUPEE ? RoomStatus.DISPONIBLE : r.getStatus();
        return new ReportResponse(
                p.getId(), r.getId(), r.getRoomNumber(), r.getName(),
                r.getBuilding() != null ? r.getBuilding().getName() : null,
                roomStatus,
                eq != null ? eq.getId() : null,
                p.getEquipmentName(),
                eq != null ? eq.isFunctional() : null,
                p.isEquipmentMarkedBroken(),
                p.getCategory(), p.getDescription(), p.getStatus(), p.getStaffComment(),
                p.isMaintenanceRequested(),
                u.getFirstName() + " " + u.getLastName(), u.getEmail(), u.getRole().getName(),
                p.getCreatedAt(), p.getUpdatedAt(), p.getResolvedAt());
    }
}
