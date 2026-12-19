package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.repository.*;
import com.smartcampus.smartcampus.service.EmailService;
import com.smartcampus.smartcampus.service.JwtService;
import com.smartcampus.smartcampus.service.SettingsService;

import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Sprint 5 — Tests d'intégration : tableau de bord et validation groupée du Personnel, paramètres,
 * statistiques et tableau de bord de l'Admin, D6 (confirmation de l'adresse Admin), Swagger (H2, profil « test »).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Sprint 5 — Pilotage et mise en production")
class Sprint5IntegrationTest {

    @Autowired private MockMvc            mockMvc;
    @Autowired private RoleRepository     roleRepository;
    @Autowired private UserRepository     userRepository;
    @Autowired private RoomRepository     roomRepository;
    @Autowired private BuildingRepository buildingRepository;
    @Autowired private BookingRepository  bookingRepository;
    @Autowired private PasswordEncoder    passwordEncoder;
    @Autowired private JwtService         jwtService;
    @Autowired private SettingsService    settingsService;
    @MockitoSpyBean private EmailService  emailService;

    private User etudiant, professeur, personnel, admin;
    private String etuToken, profToken, staffToken, adminToken;
    private Room room;

    @BeforeEach
    void setUp() {
        settingsService.invalidate();
        etudiant   = user("s5.etu@etu.univ.fr", "ETUDIANT");
        professeur = user("prof.s5@univ.fr", "PROFESSEUR");
        personnel  = user("personnel.s5@univ.fr", "PERSONNEL");
        admin      = user("s5.root@admin.univ.fr", "ADMIN");
        etuToken   = jwtService.generateToken(etudiant);
        profToken  = jwtService.generateToken(professeur);
        staffToken = jwtService.generateToken(personnel);
        adminToken = jwtService.generateToken(admin);

        Building b = new Building();
        b.setName("Bâtiment S5");
        b.setFloors(1);
        buildingRepository.save(b);
        room = new Room();
        room.setRoomNumber("S501");
        room.setName("Salle Sprint 5");
        room.setBuilding(b);
        room.setFloor(0);
        room.setCapacity(20);
        room.setType(RoomType.SALLE_COURS);
        room.setStatus(RoomStatus.DISPONIBLE);
        roomRepository.save(room);
    }

    @AfterEach
    void tearDown() {
        settingsService.invalidate();
    }

    private User user(String email, String roleName) {
        Role role = roleRepository.findByName(roleName).orElseGet(() -> {
            Role r = new Role(); r.setName(roleName); return roleRepository.save(r);
        });
        User u = new User();
        u.setFirstName("Test");
        u.setLastName(roleName);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("Pass@12345"));
        u.setRole(role);
        u.setEnabled(true);
        return userRepository.save(u);
    }

    private Booking booking(User owner, BookingStatus status, LocalDateTime start, int hours) {
        Booking b = new Booking();
        b.setUser(owner);
        b.setRoom(room);
        b.setStartTime(start);
        b.setEndTime(start.plusHours(hours));
        b.setStatus(status);
        b.setCreatedAt(LocalDateTime.now());
        return bookingRepository.save(b);
    }

    private static String bearer(String t) { return "Bearer " + t; }

    private static LocalDateTime inDays(int days, int hour) {
        return LocalDateTime.now().plusDays(days).withHour(hour).truncatedTo(ChronoUnit.HOURS);
    }

    // =========================================================================
    @Nested
    @DisplayName("PERSONNEL — Vue du jour et validation groupée")
    class Personnel {

        @Test
        @DisplayName("RM-PERS-01 : la vue du jour montre demandes, occupation et maintenance (Personnel seulement)")
        void dashboard() throws Exception {
            booking(etudiant, BookingStatus.EN_ATTENTE, inDays(2, 10), 2);
            booking(professeur, BookingStatus.CONFIRMEE, LocalDateTime.now().minusMinutes(30), 2);

            mockMvc.perform(get("/api/personnel/dashboard").header("Authorization", bearer(staffToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.pendingCount", greaterThanOrEqualTo(1)))
                    .andExpect(jsonPath("$.pendingSoonest[*].roomNumber", hasItem("S501")))
                    .andExpect(jsonPath("$.occupiedNow[*].roomNumber", hasItem("S501")))
                    .andExpect(jsonPath("$.todaySchedule[*].roomNumber", hasItem("S501")))
                    .andExpect(jsonPath("$.inMaintenance").isArray())
                    .andExpect(jsonPath("$.openReports").isNumber());

            mockMvc.perform(get("/api/personnel/dashboard").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/personnel/dashboard").header("Authorization", bearer(adminToken)))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("RM-PERS-02 : refus groupé avec un motif commun ; une demande déjà traitée échoue seule")
        void bulkReject() throws Exception {
            Booking b1 = booking(etudiant, BookingStatus.EN_ATTENTE, inDays(3, 9), 2);
            Booking b2 = booking(etudiant, BookingStatus.EN_ATTENTE, inDays(3, 14), 2);
            Booking done = booking(etudiant, BookingStatus.CONFIRMEE, inDays(4, 9), 2);

            mockMvc.perform(post("/api/bookings/bulk-decision").header("Authorization", bearer(staffToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"ids\":[%d,%d,%d],\"action\":\"REJECT\",\"reason\":\"Salle réservée pour les examens\"}"
                                    .formatted(b1.getId(), b2.getId(), done.getId())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.requested").value(3))
                    .andExpect(jsonPath("$.succeeded").value(2))
                    .andExpect(jsonPath("$.failed").value(1))
                    .andExpect(jsonPath("$.results[2].success").value(false))
                    .andExpect(jsonPath("$.results[2].message", containsString("en attente")));

            Booking reloaded = bookingRepository.findById(b1.getId()).orElseThrow();
            assertThat(reloaded.getStatus()).isEqualTo(BookingStatus.REFUSEE);
            assertThat(reloaded.getDecisionReason()).isEqualTo("Salle réservée pour les examens");
            mockMvc.perform(get("/api/notifications").header("Authorization", bearer(etuToken)))
                    .andExpect(jsonPath("$.content[*].type", hasItem("BOOKING_REJECTED")));
        }

        @Test
        @DisplayName("RM-PERS-02 : validation groupée ; droits et validation de la requête")
        void bulkApprove() throws Exception {
            Booking b1 = booking(etudiant, BookingStatus.EN_ATTENTE, inDays(5, 9), 2);
            mockMvc.perform(post("/api/bookings/bulk-decision").header("Authorization", bearer(staffToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"ids\":[%d],\"action\":\"APPROVE\"}".formatted(b1.getId())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.results[0].status").value("CONFIRMEE"));

            mockMvc.perform(post("/api/bookings/bulk-decision").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[1],\"action\":\"APPROVE\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/bookings/bulk-decision").header("Authorization", bearer(staffToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[],\"action\":\"DELETE\"}"))
                    .andExpect(status().isBadRequest());
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("ADMIN — Paramètres")
    class Settings {

        @Test
        @DisplayName("RM-PARAM-01/02 : l'Admin lit et modifie ; une valeur invalide → 400 ; autres rôles → 403")
        void readAndUpdate() throws Exception {
            mockMvc.perform(get("/api/admin/settings").header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].key", hasItems("booking.pending-max-hours",
                            "quota.student-max-pending", "registration.email-domains")));

            mockMvc.perform(put("/api/admin/settings").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"values\":{\"quota.student-max-pending\":\"0\"}}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", containsString("entre 1 et 50")));

            mockMvc.perform(get("/api/admin/settings").header("Authorization", bearer(staffToken)))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("RM-PARAM-05 : un quota modifié s'applique tout de suite aux nouvelles demandes")
        void quotaAppliesImmediately() throws Exception {
            mockMvc.perform(put("/api/admin/settings").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"values\":{\"quota.student-max-pending\":\"1\"},\"reason\":\"Test\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.key=='quota.student-max-pending')].value", hasItem("1")));

            String slot = "{\"roomId\":%d,\"startTime\":\"%s\",\"endTime\":\"%s\",\"reason\":\"Révision\"}";
            mockMvc.perform(post("/api/bookings").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(slot.formatted(room.getId(), inDays(2, 9), inDays(2, 10))))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/api/bookings").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(slot.formatted(room.getId(), inDays(2, 14), inDays(2, 15))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", containsString("en attente")));
        }

        @Test
        @DisplayName("Domaines : la création des comptes par l'Admin suit la liste réglée ; la liste est publique")
        void domainsDriveAccountCreation() throws Exception {
            mockMvc.perform(put("/api/admin/settings").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"values\":{\"registration.email-domains\":\"univ.fr=PROFESSEUR,campus.ma=ETUDIANT\"}}"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/auth/email-domains"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].domain", contains("univ.fr", "campus.ma")));

            String body = "{\"firstName\":\"Sara\",\"lastName\":\"B\",\"email\":\"%s\"}";
            mockMvc.perform(post("/api/admin/users").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body.formatted("sara@campus.ma")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.role").value("ETUDIANT"));
            mockMvc.perform(post("/api/admin/users").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body.formatted("lina@etu.univ.fr")))
                    .andExpect(status().isBadRequest());
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("ADMIN — Statistiques et tableau de bord")
    class Stats {

        @Test
        @DisplayName("RM-STAT-01 à 05 : statistiques sur une période ; période invalide → 400")
        void stats() throws Exception {
            LocalDate d = LocalDate.now().minusDays(1);
            booking(professeur, BookingStatus.CONFIRMEE, d.atTime(10, 0), 2);

            mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer(adminToken))
                            .param("from", d.toString()).param("to", d.toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.period.days").value(1))
                    .andExpect(jsonPath("$.usersByRole[*].role", hasItems("ETUDIANT", "ADMIN")))
                    .andExpect(jsonPath("$.byRoom[?(@.roomNumber=='S501')].bookedHours", hasItem(2.0)))
                    .andExpect(jsonPath("$.peakHours", hasSize(12)))
                    .andExpect(jsonPath("$.requestOutcomes.byStatus.CONFIRMEE").isNumber());

            mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer(adminToken))
                            .param("from", "2026-02-01").param("to", "2026-01-01"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer(staffToken)))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("RM-STAT-06 : tableau de bord Admin")
        void dashboard() throws Exception {
            mockMvc.perform(get("/api/admin/dashboard").header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accounts.total", greaterThanOrEqualTo(4)))
                    .andExpect(jsonPath("$.accounts.byRole", hasSize(4)))
                    .andExpect(jsonPath("$.securityAlerts").isArray())
                    .andExpect(jsonPath("$.tokenBlacklistStore").value("memory"));
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("D6 — Confirmation de l'adresse Admin")
    class AdminVerification {

        @Test
        @DisplayName("RM-AUTH-16 : un compte Admin non confirmé ne peut pas se connecter avant confirmation")
        void verifyFlow() throws Exception {
            User nadia = user("nadia@admin.univ.fr", "ADMIN");
            nadia.setEmailVerificationPending(true);
            userRepository.save(nadia);

            mockMvc.perform(post("/api/auth/resend-verification").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"nadia@admin.univ.fr\"}"))
                    .andExpect(status().isOk());
            ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
            verify(emailService).sendAdminVerificationEmail(eq("nadia@admin.univ.fr"), eq("Test"), token.capture(), eq(24L));

            String login = "{\"email\":\"nadia@admin.univ.fr\",\"password\":\"%s\"}";
            // Mauvais mot de passe : message générique (rien n'est révélé)
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login.formatted("Wrong1234")))
                    .andExpect(status().isUnauthorized());
            // Bon mot de passe : 403 tant que l'adresse n'est pas confirmée
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login.formatted("Pass@12345")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.emailVerificationRequired").value(true));

            mockMvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"token\":\"%s\"}".formatted(token.getValue())))
                    .andExpect(status().isOk());
            // Usage unique
            mockMvc.perform(post("/api/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"token\":\"%s\"}".formatted(token.getValue())))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login.formatted("Pass@12345")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accessToken").isNotEmpty());
        }

        @Test
        @DisplayName("Un Admin créé par un Admin n'a rien à confirmer (le lien d'activation prouve l'adresse) ; le renvoi répond toujours pareil")
        void adminCreatedByAdmin_andResend() throws Exception {
            mockMvc.perform(post("/api/admin/users").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"firstName\":\"Ali\",\"lastName\":\"K\",\"email\":\"ali.k@admin.univ.fr\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.role").value("ADMIN"))
                    .andExpect(jsonPath("$.emailVerificationPending").value(false));
            mockMvc.perform(post("/api/auth/resend-verification").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"inconnu@admin.univ.fr\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message", containsString("Si ce compte")));
        }
    }

    // =========================================================================
    @Test
    @DisplayName("Swagger : la documentation OpenAPI est servie et contient les routes du Sprint 5")
    void openApi() throws Exception {
        mockMvc.perform(get("/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/admin/stats']").exists())
                .andExpect(jsonPath("$.paths['/api/bookings/bulk-decision']").exists());
    }
}
