package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.dto.AdminStatsResponse;
import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.repository.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("StatisticsService — Sprint 5 RM-STAT")
class StatisticsServiceTest {

    @Mock private BookingRepository       bookingRepository;
    @Mock private RoomRepository          roomRepository;
    @Mock private UserRepository          userRepository;
    @Mock private ProblemReportRepository reportRepository;
    @Mock private AuditLogRepository      auditLogRepository;

    private StatisticsService service;
    private Room a, b, disabled;
    private final LocalDate day = LocalDate.of(2026, 12, 7);   // un lundi

    @BeforeEach
    void setUp() {
        service = new StatisticsService(bookingRepository, roomRepository, userRepository, reportRepository,
                auditLogRepository, new TokenBlacklistService());
        Building bat = new Building();
        bat.setId(1L);
        bat.setName("Bâtiment A");
        a = room(1L, "A101", bat, RoomStatus.DISPONIBLE);
        b = room(2L, "A102", bat, RoomStatus.EN_MAINTENANCE);
        disabled = room(3L, "A103", bat, RoomStatus.DESACTIVEE);
        when(roomRepository.findAll()).thenReturn(List.of(a, b, disabled));
        when(userRepository.countByRoleGrouped()).thenReturn(List.<Object[]>of(
                new Object[]{"ETUDIANT", 10L, 9L}, new Object[]{"ADMIN", 1L, 1L}));
        when(bookingRepository.countByStatusCreatedBetween(any(), any(), eq(true))).thenReturn(List.<Object[]>of(
                new Object[]{BookingStatus.CONFIRMEE, 6L}, new Object[]{BookingStatus.REFUSEE, 2L},
                new Object[]{BookingStatus.EXPIREE, 2L}, new Object[]{BookingStatus.EN_ATTENTE, 1L}));
    }

    private Room room(Long id, String number, Building bat, RoomStatus status) {
        Room r = new Room();
        r.setId(id);
        r.setRoomNumber(number);
        r.setBuilding(bat);
        r.setStatus(status);
        return r;
    }

    private Booking booking(Room r, LocalDateTime start, LocalDateTime end) {
        Booking x = new Booking();
        x.setRoom(r);
        x.setStartTime(start);
        x.setEndTime(end);
        x.setStatus(BookingStatus.CONFIRMEE);
        return x;
    }

    @Test
    @DisplayName("RM-STAT-02/03/05 : taux d'occupation dans la plage 8 h – 20 h, heures de pointe, classement")
    void occupancyAndPeaks() {
        when(bookingRepository.findOverlapping(any(), any(), any())).thenReturn(List.of(
                booking(a, day.atTime(9, 0), day.atTime(12, 0)),      // 3 h
                booking(a, day.atTime(19, 0), day.atTime(22, 0)),     // 1 h dans la plage
                booking(b, day.atTime(10, 30), day.atTime(11, 30))));  // 1 h

        AdminStatsResponse s = service.stats(day, day);

        assertThat(s.period().days()).isEqualTo(1);
        assertThat(s.occupancy().rooms()).isEqualTo(2);                  // la salle désactivée est exclue
        assertThat(s.occupancy().bookedHours()).isEqualTo(5.0);
        assertThat(s.occupancy().availableHours()).isEqualTo(24.0);      // 2 salles × 12 h
        assertThat(s.occupancy().rate()).isEqualTo(20.8);
        assertThat(s.byRoom().get(0).roomNumber()).isEqualTo("A101");
        assertThat(s.byRoom().get(0).bookedHours()).isEqualTo(4.0);
        assertThat(s.byRoom().get(0).rate()).isEqualTo(33.3);
        assertThat(s.mostUsedRooms().get(0).roomNumber()).isEqualTo("A101");
        assertThat(s.leastUsedRooms().get(0).roomNumber()).isEqualTo("A102");
        assertThat(s.byBuilding()).singleElement().satisfies(bo -> assertThat(bo.bookedHours()).isEqualTo(5.0));
        assertThat(s.peakHours()).hasSize(12);
        assertThat(s.peakHours().stream().filter(h -> h.hour() == 10).findFirst().orElseThrow().bookedHours())
                .isEqualTo(1.5);
        assertThat(s.byWeekday().get(0).bookedHours()).isEqualTo(5.0);   // lundi
    }

    @Test
    @DisplayName("RM-STAT-01/04 : utilisateurs par rôle, part des demandes confirmées / refusées / expirées")
    void usersAndOutcomes() {
        when(bookingRepository.findOverlapping(any(), any(), any())).thenReturn(List.of());
        AdminStatsResponse s = service.stats(day, day);
        assertThat(s.usersByRole()).extracting(AdminStatsResponse.RoleCount::role)
                .containsExactly("ETUDIANT", "PROFESSEUR", "PERSONNEL", "ADMIN");
        assertThat(s.usersByRole().get(0).active()).isEqualTo(9);
        assertThat(s.requestOutcomes().total()).isEqualTo(11);
        assertThat(s.requestOutcomes().confirmedRate()).isEqualTo(60.0);
        assertThat(s.requestOutcomes().rejectedRate()).isEqualTo(20.0);
        assertThat(s.requestOutcomes().expiredRate()).isEqualTo(20.0);
    }

    @Test
    @DisplayName("Période : début après fin ou plus de 366 jours → 400")
    void invalidPeriod() {
        assertThatThrownBy(() -> service.stats(day, day.minusDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.stats(day.minusDays(400), day))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
