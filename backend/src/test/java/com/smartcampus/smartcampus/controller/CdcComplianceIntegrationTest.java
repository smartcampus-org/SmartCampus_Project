package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.repository.*;
import com.smartcampus.smartcampus.service.JwtService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Conformité au cahier des charges — volontairement sans {@code @Transactional} : chaque requête valide
 * ou annule sa propre transaction, comme en production (sinon le verrouillage semble marcher à tort).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Conformité au cahier des charges")
class CdcComplianceIntegrationTest {

    private static final String PASSWORD = "Pass@12345";

    @Autowired private MockMvc            mockMvc;
    @Autowired private RoleRepository     roleRepository;
    @Autowired private UserRepository     userRepository;
    @Autowired private RoomRepository     roomRepository;
    @Autowired private BuildingRepository buildingRepository;
    @Autowired private BookingRepository  bookingRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PasswordEncoder    passwordEncoder;
    @Autowired private JwtService         jwtService;

    private User student;
    private User staff;
    private Room room;

    @BeforeEach
    void setUp() {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        student = user("cdc" + tag + "@etu.univ.fr", "ETUDIANT");
        staff   = user("personnel.cdc" + tag + "@univ.fr", "PERSONNEL");

        Building b = new Building();
        b.setName("Bâtiment CDC " + tag);
        b.setFloors(1);
        buildingRepository.save(b);
        room = new Room();
        room.setRoomNumber("C" + tag);
        room.setName("Salle CDC");
        room.setBuilding(b);
        room.setFloor(0);
        room.setCapacity(20);
        room.setType(RoomType.SALLE_COURS);
        room.setStatus(RoomStatus.DISPONIBLE);
        roomRepository.save(room);
    }

    private User user(String email, String roleName) {
        User u = new User();
        u.setFirstName("Test");
        u.setLastName(roleName);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode(PASSWORD));
        u.setRole(roleRepository.findByName(roleName).orElseThrow());
        u.setEnabled(true);
        return userRepository.save(u);
    }

    private Booking booking(BookingStatus status, int days) {
        Booking b = new Booking();
        b.setUser(student);
        b.setRoom(room);
        b.setStartTime(slot(days, 10));
        b.setEndTime(slot(days, 12));
        b.setStatus(status);
        b.setReason("Révision");
        return bookingRepository.save(b);
    }

    private static LocalDateTime slot(int days, int hour) {
        return LocalDateTime.now().plusDays(days).withHour(hour).truncatedTo(ChronoUnit.HOURS);
    }

    private ResultActions login(String password, String ip) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + student.getEmail() + "\",\"password\":\"" + password + "\"}"));
    }

    private String bearer(User u) {
        return "Bearer " + jwtService.generateToken(u);
    }

    private ResultActions edit(Booking b, User actor, LocalDateTime start, LocalDateTime end) throws Exception {
        return mockMvc.perform(put("/api/bookings/" + b.getId()).header("Authorization", bearer(actor))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"roomId\":" + room.getId() + ",\"startTime\":\"" + start + "\",\"endTime\":\"" + end
                        + "\",\"reason\":\"Nouveau motif\"}"));
    }

    // ── RM-AUTH-09 / RM-AUTH-10 ───────────────────────────────────────────────

    @Test
    @DisplayName("RM-AUTH-09 : 5 échecs verrouillent le compte, même avec le bon mot de passe ensuite")
    void fiveFailures_lockAccount() throws Exception {
        for (int i = 1; i <= 5; i++) {
            login("Mauvais123", "10.0.0.1").andExpect(status().isUnauthorized());
            assertThat(userRepository.findByEmail(student.getEmail()).orElseThrow().getFailedLoginAttempts()).isEqualTo(i);
        }
        User locked = userRepository.findByEmail(student.getEmail()).orElseThrow();
        assertThat(locked.isLocked()).isTrue();
        assertThat(locked.getLockedUntil()).isBetween(LocalDateTime.now().plusMinutes(14), LocalDateTime.now().plusMinutes(16));

        login(PASSWORD, "10.0.0.1").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("verrouillé")));

        // Après les 15 minutes, la connexion fonctionne de nouveau
        locked.setLockedUntil(LocalDateTime.now().minusMinutes(1));
        userRepository.save(locked);
        login(PASSWORD, "10.0.0.1").andExpect(status().isOk());
    }

    @Test
    @DisplayName("RM-AUTH-10 : une connexion réussie remet le compteur à zéro")
    void success_resetsCounter() throws Exception {
        for (int i = 0; i < 4; i++) login("Mauvais123", "10.0.0.1").andExpect(status().isUnauthorized());
        login(PASSWORD, "10.0.0.1").andExpect(status().isOk());
        assertThat(userRepository.findByEmail(student.getEmail()).orElseThrow().getFailedLoginAttempts()).isZero();
    }

    // ── RM-SEC-05 ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("RM-SEC-05 : le journal enregistre l'adresse IP de chaque client")
    void audit_storesClientIp() throws Exception {
        login("Mauvais123", "10.9.8.7").andExpect(status().isUnauthorized());
        login(PASSWORD, "10.9.8.8").andExpect(status().isOk());

        // Écriture asynchrone : on attend au plus 5 s
        List<AuditLog> logs = List.of();
        for (int i = 0; i < 50; i++) {
            logs = auditLogRepository.findTop10ByEmailOrderByCreatedAtDesc(student.getEmail());
            if (logs.stream().anyMatch(l -> AuditLog.LOGIN_FAILURE.equals(l.getEventType()))
                    && logs.stream().anyMatch(l -> AuditLog.LOGIN_SUCCESS.equals(l.getEventType()))) break;
            Thread.sleep(100);
        }
        assertThat(logs).filteredOn(l -> AuditLog.LOGIN_FAILURE.equals(l.getEventType()))
                .extracting(AuditLog::getIpAddress).containsExactly("10.9.8.7");
        assertThat(logs).filteredOn(l -> AuditLog.LOGIN_SUCCESS.equals(l.getEventType()))
                .extracting(AuditLog::getIpAddress).containsExactly("10.9.8.8");
    }

    // ── RM-BOOK-02 / RM-PERS-02 ───────────────────────────────────────────────

    @Test
    @DisplayName("RM-BOOK-02 : un refus sans motif est rejeté (400) et la demande reste en attente")
    void reject_requiresReason() throws Exception {
        Booking b = booking(BookingStatus.EN_ATTENTE, 3);
        for (String body : List.of("{}", "{\"reason\":\"   \"}")) {
            mockMvc.perform(patch("/api/bookings/" + b.getId() + "/reject").header("Authorization", bearer(staff))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", containsString("motif")));
        }
        mockMvc.perform(post("/api/bookings/bulk-decision").header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + b.getId() + "],\"action\":\"REJECT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("motif")));
        assertThat(bookingRepository.findById(b.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.EN_ATTENTE);

        mockMvc.perform(patch("/api/bookings/" + b.getId() + "/reject").header("Authorization", bearer(staff))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Examen\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decisionReason").value("Examen"));
    }

    // ── SC-125 / RM-BOOK-08 ───────────────────────────────────────────────────

    @Test
    @DisplayName("SC-125 : l'auteur modifie sa demande en attente ; confirmée → 400, autre utilisateur → 403")
    void edit_pendingOnly_ownerOnly() throws Exception {
        Booking pending = booking(BookingStatus.EN_ATTENTE, 3);
        edit(pending, student, slot(3, 11), slot(3, 13)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.reason").value("Nouveau motif"));
        assertThat(bookingRepository.findById(pending.getId()).orElseThrow().getStartTime()).isEqualTo(slot(3, 11));

        edit(pending, staff, slot(3, 14), slot(3, 15)).andExpect(status().isForbidden());

        Booking confirmed = booking(BookingStatus.CONFIRMEE, 4);
        edit(confirmed, student, slot(4, 14), slot(4, 15)).andExpect(status().isBadRequest());

        // Créneau déjà pris par une autre réservation
        edit(pending, student, slot(4, 11), slot(4, 13)).andExpect(status().isConflict());
    }
}
