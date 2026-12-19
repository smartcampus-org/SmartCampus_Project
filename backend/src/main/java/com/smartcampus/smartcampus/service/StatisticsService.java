package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.AdminDashboardResponse;
import com.smartcampus.smartcampus.dto.AdminStatsResponse;
import com.smartcampus.smartcampus.dto.AdminStatsResponse.*;
import com.smartcampus.smartcampus.dto.AuditLogResponse;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.repository.*;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Sprint 5 — Épic ADM — Statistiques et tableau de bord de l'Administrateur.
 * <ul>
 *   <li>RM-STAT-01 : utilisateurs par rôle (total et actifs).</li>
 *   <li>RM-STAT-02 : taux d'occupation par salle, par bâtiment et global sur une période
 *       = heures réservées (CONFIRMEE) comprises entre {@value #OPENING_HOUR} h et {@value #CLOSING_HOUR} h,
 *       divisées par les heures d'ouverture des salles en service (non désactivées), tous les jours.</li>
 *   <li>RM-STAT-03 : heures de pointe (heures réservées par tranche d'une heure) et par jour de la semaine.</li>
 *   <li>RM-STAT-04 : part des demandes étudiantes confirmées, refusées et expirées (créées sur la période,
 *       rapportées aux demandes décidées).</li>
 *   <li>RM-STAT-05 : les {@value #TOP} salles les plus et les moins utilisées.</li>
 *   <li>Période : par défaut les 30 derniers jours ; au plus {@value #MAX_DAYS} jours ; début après fin → 400.</li>
 *   <li>RM-STAT-06 : tableau de bord — comptes, réservations du jour, demandes en attente, signalements
 *       ouverts, échecs de connexion (24 h), verrouillages (7 jours) et alertes de sécurité récentes.</li>
 * </ul>
 */
@Service
public class StatisticsService {

    public static final int OPENING_HOUR = 8;
    public static final int CLOSING_HOUR = 20;
    static final int MAX_DAYS = 366;
    static final int DEFAULT_DAYS = 30;
    static final int TOP = 5;
    static final String[] WEEKDAYS = {"Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche"};

    /** Événements montrés comme alertes, même réussis. */
    static final Set<String> SENSITIVE_EVENTS = Set.of(AuditLog.ACCOUNT_LOCKED, AuditLog.ADMIN_ACTION_DENIED,
            AuditLog.ROLE_CHANGE, AuditLog.ACCOUNT_DISABLED, AuditLog.SETTINGS_CHANGE, AuditLog.MAIN_ADMIN_CREATED,
            AuditLog.EMAIL_VERIFIED, "AUDIT_EXPORT");

    private final BookingRepository       bookingRepository;
    private final RoomRepository          roomRepository;
    private final UserRepository          userRepository;
    private final ProblemReportRepository reportRepository;
    private final AuditLogRepository      auditLogRepository;
    private final TokenBlacklistService   tokenBlacklistService;

    public StatisticsService(BookingRepository bookingRepository, RoomRepository roomRepository,
                             UserRepository userRepository, ProblemReportRepository reportRepository,
                             AuditLogRepository auditLogRepository, TokenBlacklistService tokenBlacklistService) {
        this.bookingRepository     = bookingRepository;
        this.roomRepository        = roomRepository;
        this.userRepository        = userRepository;
        this.reportRepository      = reportRepository;
        this.auditLogRepository    = auditLogRepository;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    // ── RM-STAT-01 à 05 ─────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public AdminStatsResponse stats(LocalDate from, LocalDate to) {
        LocalDate end   = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1L);
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("La date de début doit précéder la date de fin.");
        }
        int days = (int) (end.toEpochDay() - start.toEpochDay() + 1);
        if (days > MAX_DAYS) {
            throw new IllegalArgumentException("La période ne peut pas dépasser " + MAX_DAYS + " jours.");
        }
        LocalDateTime pFrom = start.atStartOfDay();
        LocalDateTime pTo   = end.plusDays(1).atStartOfDay();
        double openHoursPerRoom = (double) days * (CLOSING_HOUR - OPENING_HOUR);

        // Salles en service (non désactivées)
        List<Room> rooms = roomRepository.findAll().stream()
                .filter(r -> r.getStatus() != RoomStatus.DESACTIVEE)
                .sorted(Comparator.comparing(Room::getRoomNumber))
                .toList();
        Map<Long, double[]> perRoom = new LinkedHashMap<>();   // [minutes, réservations]
        rooms.forEach(r -> perRoom.put(r.getId(), new double[2]));

        double[] perHour = new double[24];
        double[] perWeekday = new double[7];
        for (Booking b : bookingRepository.findOverlapping(EnumSet.of(BookingStatus.CONFIRMEE), pFrom, pTo)) {
            double[] acc = perRoom.get(b.getRoom().getId());
            LocalDateTime s = max(b.getStartTime(), pFrom);
            LocalDateTime e = min(b.getEndTime(), pTo);
            if (!s.isBefore(e)) continue;
            long minutes = 0;
            for (LocalDate d = s.toLocalDate(); !d.atStartOfDay().isAfter(e); d = d.plusDays(1)) {
                for (int h = OPENING_HOUR; h < CLOSING_HOUR; h++) {
                    long m = overlapMinutes(s, e, d.atTime(h, 0), d.atTime(h, 0).plusHours(1));
                    if (m > 0) {
                        minutes += m;
                        perHour[h] += m;
                        perWeekday[d.getDayOfWeek().getValue() - 1] += m;
                    }
                }
            }
            if (acc != null) {
                acc[0] += minutes;
                acc[1] += 1;
            }
        }

        List<RoomUsage> byRoom = new ArrayList<>();
        Map<Long, double[]> perBuilding = new LinkedHashMap<>();  // [minutes, salles]
        Map<Long, String> buildingNames = new HashMap<>();
        for (Room r : rooms) {
            double[] acc = perRoom.get(r.getId());
            double hours = acc[0] / 60.0;
            Building bld = r.getBuilding();
            byRoom.add(new RoomUsage(r.getId(), r.getRoomNumber(), r.getName(), bld != null ? bld.getName() : null,
                    (long) acc[1], round(hours), rate(hours, openHoursPerRoom)));
            if (bld != null) {
                double[] ba = perBuilding.computeIfAbsent(bld.getId(), k -> new double[2]);
                ba[0] += acc[0];
                ba[1] += 1;
                buildingNames.put(bld.getId(), bld.getName());
            }
        }

        List<BuildingOccupancy> byBuilding = perBuilding.entrySet().stream()
                .map(e -> {
                    double hours = e.getValue()[0] / 60.0;
                    double avail = e.getValue()[1] * openHoursPerRoom;
                    return new BuildingOccupancy(e.getKey(), buildingNames.get(e.getKey()), (int) e.getValue()[1],
                            round(hours), round(avail), rate(hours, avail));
                })
                .sorted(Comparator.comparing(BuildingOccupancy::buildingName))
                .toList();

        double totalHours = byRoom.stream().mapToDouble(RoomUsage::bookedHours).sum();
        double totalAvail = rooms.size() * openHoursPerRoom;
        Occupancy occupancy = new Occupancy(rooms.size(), round(totalHours), round(totalAvail),
                rate(totalHours, totalAvail));

        List<HourSlot> peak = new ArrayList<>();
        for (int h = OPENING_HOUR; h < CLOSING_HOUR; h++) peak.add(new HourSlot(h, round(perHour[h] / 60.0)));
        List<WeekdaySlot> weekdays = new ArrayList<>();
        for (int d = 0; d < 7; d++) weekdays.add(new WeekdaySlot(d + 1, WEEKDAYS[d], round(perWeekday[d] / 60.0)));

        Comparator<RoomUsage> byUse = Comparator.comparingDouble(RoomUsage::bookedHours)
                .thenComparingLong(RoomUsage::bookings);
        List<RoomUsage> sortedDesc = byRoom.stream()
                .sorted(byUse.reversed().thenComparing(RoomUsage::roomNumber)).toList();
        List<RoomUsage> sortedAsc = byRoom.stream()
                .sorted(byUse.thenComparing(RoomUsage::roomNumber)).toList();

        return new AdminStatsResponse(
                new Period(start, end, days, OPENING_HOUR, CLOSING_HOUR),
                usersByRole(), occupancy, byBuilding, sortedDesc, peak, weekdays,
                requestOutcomes(pFrom, pTo),
                sortedDesc.stream().limit(TOP).toList(),
                sortedAsc.stream().limit(TOP).toList());
    }

    List<RoleCount> usersByRole() {
        Map<String, RoleCount> m = new TreeMap<>();
        for (String role : List.of("ETUDIANT", "PROFESSEUR", "PERSONNEL", "ADMIN")) m.put(role, new RoleCount(role, 0, 0));
        for (Object[] row : userRepository.countByRoleGrouped()) {
            String role = (String) row[0];
            m.put(role, new RoleCount(role, ((Number) row[1]).longValue(),
                    row[2] != null ? ((Number) row[2]).longValue() : 0));
        }
        List<RoleCount> out = new ArrayList<>();
        for (String role : List.of("ETUDIANT", "PROFESSEUR", "PERSONNEL", "ADMIN")) out.add(m.remove(role));
        out.addAll(m.values());
        return out;
    }

    RequestOutcomes requestOutcomes(LocalDateTime from, LocalDateTime to) {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (BookingStatus s : BookingStatus.values()) byStatus.put(s.name(), 0L);
        long total = 0;
        for (Object[] row : bookingRepository.countByStatusCreatedBetween(from, to, true)) {
            long n = ((Number) row[1]).longValue();
            byStatus.put(row[0].toString(), n);
            total += n;
        }
        long confirmed = byStatus.getOrDefault("CONFIRMEE", 0L);
        long rejected  = byStatus.getOrDefault("REFUSEE", 0L);
        long expired   = byStatus.getOrDefault("EXPIREE", 0L);
        double decided = confirmed + rejected + expired;
        return new RequestOutcomes(total, byStatus,
                rate(confirmed, decided), rate(rejected, decided), rate(expired, decided));
    }

    // ── RM-STAT-06 ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        List<RoleCount> byRole = usersByRole();
        long total  = byRole.stream().mapToLong(RoleCount::total).sum();
        long active = byRole.stream().mapToLong(RoleCount::active).sum();

        List<AuditLogResponse> alerts = auditLogRepository.findAll(alertSpec(now.minusDays(7)),
                        PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")))
                .map(AuditLogQueryService::toResponse).getContent();

        return new AdminDashboardResponse(now,
                new AdminDashboardResponse.Accounts(total, active, userRepository.countByEnabledFalse(),
                        userRepository.countLocked(now), userRepository.countByEmailVerificationPendingTrue(), byRole),
                bookingRepository.countActiveStartingBetween(today.atStartOfDay(), today.plusDays(1).atStartOfDay()),
                bookingRepository.countByStatus(BookingStatus.EN_ATTENTE),
                reportRepository.countByStatus(ReportStatus.OUVERT) + reportRepository.countByStatus(ReportStatus.EN_COURS),
                auditLogRepository.countByEventTypeAndCreatedAtAfter(AuditLog.LOGIN_FAILURE, now.minusHours(24)),
                auditLogRepository.countByEventTypeAndCreatedAtAfter(AuditLog.ACCOUNT_LOCKED, now.minusDays(7)),
                alerts, tokenBlacklistService.storeName());
    }

    /** Alertes : événements sensibles, ou tout échec autre qu'un simple mot de passe erroné. */
    static Specification<AuditLog> alertSpec(LocalDateTime since) {
        return (root, q, cb) -> {
            Predicate recent = cb.greaterThanOrEqualTo(root.get("createdAt"), since);
            Predicate sensitive = root.get("eventType").in(SENSITIVE_EVENTS);
            Predicate failure = cb.and(cb.equal(root.get("outcome"), AuditLog.FAILURE),
                    cb.notEqual(root.get("eventType"), AuditLog.LOGIN_FAILURE));
            return cb.and(recent, cb.or(sensitive, failure));
        };
    }

    // ── Outils ──────────────────────────────────────────────────────────────

    static long overlapMinutes(LocalDateTime s1, LocalDateTime e1, LocalDateTime s2, LocalDateTime e2) {
        LocalDateTime s = max(s1, s2);
        LocalDateTime e = min(e1, e2);
        return s.isBefore(e) ? Duration.between(s, e).toMinutes() : 0;
    }

    static double rate(double part, double whole) {
        return whole <= 0 ? 0 : Math.round(part / whole * 1000.0) / 10.0;   // pourcentage, 1 décimale
    }

    static double round(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) { return a.isAfter(b) ? a : b; }
    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) { return a.isBefore(b) ? a : b; }
}
