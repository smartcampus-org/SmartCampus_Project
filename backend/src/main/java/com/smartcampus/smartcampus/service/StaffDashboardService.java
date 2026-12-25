package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.*;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.exception.*;
import com.smartcampus.smartcampus.repository.*;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Sprint 5 — Épic PERSONNEL.
 * <ul>
 *   <li>RM-PERS-01 : vue du jour — demandes à traiter (les plus proches d'abord), planning du jour,
 *       salles occupées maintenant, salles en maintenance, signalements ouverts, équipements en panne.</li>
 *   <li>RM-PERS-02 : validation ou refus groupé (50 demandes au plus). Chaque demande est traitée
 *       séparément avec les règles habituelles (D3, D5) : une erreur sur l'une n'annule pas les autres.
 *       Le motif de refus est commun et obligatoire. Chaque décision est journalisée et notifiée comme une décision
 *       unitaire, et le lot est résumé dans le journal ({@code BOOKING_BULK_DECISION}).</li>
 * </ul>
 */
@Service
public class StaffDashboardService {

    static final int PENDING_PREVIEW = 10;
    static final int REPORT_PREVIEW  = 5;

    private final BookingService          bookingService;
    private final BookingRepository       bookingRepository;
    private final RoomRepository          roomRepository;
    private final ReportService           reportService;
    private final ProblemReportRepository reportRepository;
    private final EquipmentRepository     equipmentRepository;
    private final AuditService            auditService;

    public StaffDashboardService(BookingService bookingService, BookingRepository bookingRepository,
                                 RoomRepository roomRepository, ReportService reportService,
                                 ProblemReportRepository reportRepository, EquipmentRepository equipmentRepository,
                                 AuditService auditService) {
        this.bookingService      = bookingService;
        this.bookingRepository   = bookingRepository;
        this.roomRepository      = roomRepository;
        this.reportService       = reportService;
        this.reportRepository    = reportRepository;
        this.equipmentRepository = equipmentRepository;
        this.auditService        = auditService;
    }

    /** RM-PERS-01 — Vue du jour. */
    @Transactional(readOnly = true)
    public StaffDashboardResponse today() {
        LocalDateTime now   = LocalDateTime.now();
        LocalDate     today = now.toLocalDate();

        var pending = bookingService.findPending(PageRequest.of(0, PENDING_PREVIEW));
        List<BookingResponse> schedule = bookingService.findScheduleBetween(today.atStartOfDay(),
                today.plusDays(1).atStartOfDay());

        List<StaffDashboardResponse.OccupiedRoom> occupied = bookingRepository
                .findOverlapping(EnumSet.of(BookingStatus.CONFIRMEE), now, now.plusSeconds(1)).stream()
                .map(b -> new StaffDashboardResponse.OccupiedRoom(
                        b.getRoom().getId(), b.getRoom().getRoomNumber(), b.getRoom().getName(),
                        b.getRoom().getBuilding() != null ? b.getRoom().getBuilding().getName() : null,
                        b.getId(), b.getUser().getFirstName() + " " + b.getUser().getLastName(), b.getEndTime()))
                .sorted(Comparator.comparing(StaffDashboardResponse.OccupiedRoom::until))
                .toList();

        List<StaffDashboardResponse.MaintenanceRoom> maintenance = roomRepository
                .findByStatus(RoomStatus.EN_MAINTENANCE).stream()
                .map(r -> new StaffDashboardResponse.MaintenanceRoom(r.getId(), r.getRoomNumber(), r.getName(),
                        r.getBuilding() != null ? r.getBuilding().getName() : null, r.getUpdatedAt(),
                        reportRepository.countByRoomIdAndStatusIn(r.getId(), ReportService.UNRESOLVED)))
                .sorted(Comparator.comparing(StaffDashboardResponse.MaintenanceRoom::roomNumber))
                .toList();

        return new StaffDashboardResponse(today, now,
                pending.getTotalElements(), pending.getContent(), schedule, occupied, maintenance,
                reportRepository.countByStatus(ReportStatus.OUVERT),
                reportRepository.countByStatus(ReportStatus.EN_COURS),
                reportService.findForStaff(null, null, PageRequest.of(0, REPORT_PREVIEW)).getContent(),
                equipmentRepository.countByFunctionalFalse());
    }

    /**
     * RM-PERS-02 — Traitement groupé. Volontairement sans transaction englobante :
     * chaque appel à {@link BookingService} a la sienne, donc un échec n'annule pas les autres.
     */
    public BulkDecisionResponse decide(BulkDecisionRequest request, String staffEmail) {
        boolean approve = "APPROVE".equals(request.action());
        if (!approve) BookingService.ensureRejectReason(request.reason());
        String reason = request.reason() != null && !request.reason().isBlank() ? request.reason().trim() : null;

        List<BulkDecisionResponse.Item> results = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(request.ids())) {
            try {
                BookingResponse b = approve ? bookingService.approve(id, staffEmail)
                                            : bookingService.reject(id, staffEmail, reason);
                results.add(new BulkDecisionResponse.Item(id, true, b.status().name(), b.roomNumber(), null));
            } catch (BookingNotFoundException | BookingRuleException | RoomNotAvailableException e) {
                results.add(new BulkDecisionResponse.Item(id, false, null, null, e.getMessage()));
            } catch (RuntimeException e) {
                results.add(new BulkDecisionResponse.Item(id, false, null, null,
                        "Cette demande n'a pas pu être traitée."));
            }
        }

        int ok = (int) results.stream().filter(BulkDecisionResponse.Item::success).count();
        auditService.log(AuditLog.BOOKING_BULK_DECISION, staffEmail,
                (approve ? "Validation" : "Refus") + " groupé : " + ok + " sur " + results.size()
                        + " demande(s) traitée(s)" + (reason != null && !approve ? " — motif : " + reason : ""),
                ok == results.size() ? AuditLog.SUCCESS : AuditLog.FAILURE);

        return new BulkDecisionResponse(request.action(), results.size(), ok, results.size() - ok, results);
    }
}
