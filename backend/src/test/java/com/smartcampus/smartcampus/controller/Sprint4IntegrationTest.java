package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.repository.*;
import com.smartcampus.smartcampus.service.JwtService;
import com.smartcampus.smartcampus.service.NotificationService;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Sprint 4 — Tests d'intégration : notifications, signalements, administration des comptes,
 * journal de sécurité (H2, profil « test »).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Sprint 4 — Notifications, signalements et administration")
class Sprint4IntegrationTest {

    @Autowired private MockMvc               mockMvc;
    @Autowired private RoleRepository        roleRepository;
    @Autowired private UserRepository        userRepository;
    @Autowired private RoomRepository        roomRepository;
    @Autowired private BuildingRepository    buildingRepository;
    @Autowired private BookingRepository     bookingRepository;
    @Autowired private EquipmentRepository   equipmentRepository;
    @Autowired private ProblemReportRepository reportRepository;
    @Autowired private PasswordEncoder       passwordEncoder;
    @Autowired private JwtService            jwtService;
    @Autowired private NotificationService   notificationService;

    private User etudiant, professeur, personnel, admin;
    private String etuToken, profToken, staffToken, adminToken;
    private Room room;

    @BeforeEach
    void setUp() {
        etudiant   = user("s4.etu@etu.univ.fr", "ETUDIANT");
        professeur = user("prof.s4@univ.fr", "PROFESSEUR");
        personnel  = user("personnel.s4@univ.fr", "PERSONNEL");
        admin      = user("s4.root@admin.univ.fr", "ADMIN");
        etuToken   = jwtService.generateToken(etudiant);
        profToken  = jwtService.generateToken(professeur);
        staffToken = jwtService.generateToken(personnel);
        adminToken = jwtService.generateToken(admin);

        Building b = new Building();
        b.setName("Bâtiment S4");
        b.setFloors(1);
        buildingRepository.save(b);

        room = new Room();
        room.setRoomNumber("S401");
        room.setName("Salle Sprint 4");
        room.setBuilding(b);
        room.setFloor(0);
        room.setCapacity(20);
        room.setType(RoomType.SALLE_COURS);
        room.setStatus(RoomStatus.DISPONIBLE);
        roomRepository.save(room);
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

    private static String bearer(String t) { return "Bearer " + t; }

    // =========================================================================
    @Nested
    @DisplayName("NOTIF — Centre de notifications")
    class Notifications {

        @Test
        @DisplayName("Liste triée, compteur de non lues, marquer comme lu / tout lire")
        void bellFlow() throws Exception {
            notificationService.notify(etudiant, NotificationType.ACCOUNT, "Première", "m1", null);
            notificationService.notify(etudiant, NotificationType.BOOKING_CONFIRMED, "Seconde", "m2", "/mes-reservations");

            mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.count").value(2));

            String body = mockMvc.perform(get("/api/notifications").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(2)))
                    .andExpect(jsonPath("$.content[0].title").value("Seconde"))
                    .andReturn().getResponse().getContentAsString();
            long id = Long.parseLong(body.replaceAll("(?s).*?\"id\":(\\d+).*", "$1"));

            mockMvc.perform(patch("/api/notifications/" + id + "/read").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.read").value(true));
            mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(etuToken)))
                    .andExpect(jsonPath("$.count").value(1));

            // RM-NOTIF-01 : un autre utilisateur ne peut pas la toucher
            mockMvc.perform(patch("/api/notifications/" + id + "/read").header("Authorization", bearer(profToken)))
                    .andExpect(status().isNotFound());

            mockMvc.perform(patch("/api/notifications/read-all").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", bearer(etuToken)))
                    .andExpect(jsonPath("$.count").value(0));
        }

        @Test
        @DisplayName("Sans token → refusé")
        void noToken() throws Exception {
            mockMvc.perform(get("/api/notifications")).andExpect(status().isForbidden());
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("SIGNAL — Signalements")
    class Reports {

        private String reportJson() {
            return """
                {"roomId":%d,"category":"EQUIPEMENT","description":"Le vidéoprojecteur ne s'allume plus."}
                """.formatted(room.getId());
        }

        private long createReport() throws Exception {
            String body = mockMvc.perform(post("/api/reports").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON).content(reportJson()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("OUVERT"))
                    .andReturn().getResponse().getContentAsString();
            return Long.parseLong(body.replaceAll("(?s).*?\"id\":(\\d+).*", "$1"));
        }

        @Test
        @DisplayName("RM-REP-01 : droits par rôle")
        void rolesMatrix() throws Exception {
            mockMvc.perform(post("/api/reports").header("Authorization", bearer(profToken))
                    .contentType(MediaType.APPLICATION_JSON).content(reportJson()))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/api/reports").header("Authorization", bearer(staffToken))
                    .contentType(MediaType.APPLICATION_JSON).content(reportJson()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/reports").header("Authorization", bearer(adminToken))
                    .contentType(MediaType.APPLICATION_JSON).content(reportJson()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/reports").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/reports").header("Authorization", bearer(staffToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)));
        }

        @Test
        @DisplayName("RM-REP-02 : description trop courte → 400 ; RM-REP-03 : doublon → 409")
        void validationAndDuplicate() throws Exception {
            mockMvc.perform(post("/api/reports").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"roomId\":%d,\"category\":\"AUTRE\",\"description\":\"court\"}".formatted(room.getId())))
                    .andExpect(status().isBadRequest());
            createReport();
            mockMvc.perform(post("/api/reports").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON).content(reportJson()))
                    .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("RM-REP-04/05 : le Personnel traite, l'auteur est notifié et suit son signalement")
        void handleFlow() throws Exception {
            long id = createReport();
            mockMvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", bearer(staffToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"RESOLU\",\"comment\":\"Lampe changée\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("RESOLU"))
                    .andExpect(jsonPath("$.resolvedAt").isNotEmpty());

            mockMvc.perform(get("/api/reports/my").header("Authorization", bearer(etuToken)))
                    .andExpect(jsonPath("$.content[0].staffComment").value("Lampe changée"));
            mockMvc.perform(get("/api/notifications").header("Authorization", bearer(etuToken)))
                    .andExpect(jsonPath("$.content[0].type").value("REPORT_STATUS_CHANGED"));

            // Résolu = définitif
            mockMvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", bearer(staffToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"EN_COURS\"}"))
                    .andExpect(status().isConflict());
            // L'étudiant ne traite pas
            mockMvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLU\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("RM-REP-06 : maintenance depuis un signalement, avec confirmation si réservations futures")
        void maintenanceFromReport() throws Exception {
            long id = createReport();
            Booking b = new Booking();
            b.setUser(professeur);
            b.setRoom(room);
            b.setStartTime(LocalDateTime.now().plusDays(3).truncatedTo(ChronoUnit.HOURS));
            b.setEndTime(b.getStartTime().plusHours(2));
            b.setStatus(BookingStatus.CONFIRMEE);
            b.setCreatedAt(LocalDateTime.now());
            bookingRepository.save(b);

            mockMvc.perform(post("/api/reports/" + id + "/maintenance").header("Authorization", bearer(staffToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.confirmationRequired").value(true));

            mockMvc.perform(post("/api/reports/" + id + "/maintenance").header("Authorization", bearer(staffToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"confirmCancellation\":true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("EN_COURS"))
                    .andExpect(jsonPath("$.roomStatus").value("EN_MAINTENANCE"))
                    .andExpect(jsonPath("$.maintenanceRequested").value(true));

            assertThat(bookingRepository.findById(b.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.ANNULEE);
            // NOTIF — le professeur est prévenu de l'annulation
            mockMvc.perform(get("/api/notifications").header("Authorization", bearer(profToken)))
                    .andExpect(jsonPath("$.content[*].type", hasItem("BOOKING_CANCELLED")));
        }

        @Test
        @DisplayName("RM-REP-07/08/09 : équipement en panne sans bloquer la salle, remis en service à la résolution")
        void equipmentOutOfOrderFlow() throws Exception {
            Equipment eq = new Equipment();
            eq.setName("Vidéoprojecteur S401");
            eq.setType("PROJECTEUR");
            eq.setQuantity(1);
            eq.setFunctional(true);
            eq.setRoom(room);
            equipmentRepository.save(eq);

            String body = mockMvc.perform(post("/api/reports").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                {"roomId":%d,"equipmentId":%d,"category":"EQUIPEMENT","description":"Le vidéoprojecteur ne s'allume plus."}
                                """.formatted(room.getId(), eq.getId())))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.equipmentId").value(eq.getId()))
                    .andExpect(jsonPath("$.equipmentName").value("Vidéoprojecteur S401"))
                    .andExpect(jsonPath("$.equipmentFunctional").value(true))
                    .andReturn().getResponse().getContentAsString();
            long id = Long.parseLong(body.replaceAll("(?s).*?\"id\":(\\d+).*", "$1"));

            // Seul le Personnel peut marquer l'équipement en panne
            mockMvc.perform(post("/api/reports/" + id + "/equipment-out-of-order").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/reports/" + id + "/equipment-out-of-order").header("Authorization", bearer(staffToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("EN_COURS"))
                    .andExpect(jsonPath("$.equipmentFunctional").value(false))
                    .andExpect(jsonPath("$.equipmentMarkedBroken").value(true))
                    .andExpect(jsonPath("$.roomStatus").value("DISPONIBLE"));
            assertThat(equipmentRepository.findById(eq.getId()).orElseThrow().isFunctional()).isFalse();
            assertThat(roomRepository.findById(room.getId()).orElseThrow().getStatus()).isEqualTo(RoomStatus.DISPONIBLE);
            // Déjà hors service → 409
            mockMvc.perform(post("/api/reports/" + id + "/equipment-out-of-order").header("Authorization", bearer(staffToken)))
                    .andExpect(status().isConflict());

            // Résolution → l'équipement repasse en service
            mockMvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", bearer(staffToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLU\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.equipmentFunctional").value(true))
                    .andExpect(jsonPath("$.equipmentMarkedBroken").value(false));
            assertThat(equipmentRepository.findById(eq.getId()).orElseThrow().isFunctional()).isTrue();
        }

        @Test
        @DisplayName("RM-REP-07 : équipement d'une autre salle → 404 ; signalement sans équipement → 409 « en panne »")
        void equipmentErrors() throws Exception {
            Room other = new Room();
            other.setRoomNumber("S402");
            other.setName("Autre salle");
            other.setBuilding(room.getBuilding());
            other.setFloor(0);
            other.setCapacity(10);
            other.setType(RoomType.SALLE_COURS);
            other.setStatus(RoomStatus.DISPONIBLE);
            roomRepository.save(other);
            Equipment eq = new Equipment();
            eq.setName("Écran");
            eq.setType("ECRAN");
            eq.setQuantity(1);
            eq.setRoom(other);
            equipmentRepository.save(eq);

            mockMvc.perform(post("/api/reports").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                {"roomId":%d,"equipmentId":%d,"category":"EQUIPEMENT","description":"L'écran reste noir en permanence."}
                                """.formatted(room.getId(), eq.getId())))
                    .andExpect(status().isNotFound());

            long id = createReport();
            mockMvc.perform(post("/api/reports/" + id + "/equipment-out-of-order").header("Authorization", bearer(staffToken)))
                    .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Suppression d'un équipement signalé : le signalement garde le nom de l'équipement")
        void deleteReportedEquipment() throws Exception {
            Equipment eq = new Equipment();
            eq.setName("Tableau interactif");
            eq.setType("TABLEAU");
            eq.setQuantity(1);
            eq.setRoom(room);
            equipmentRepository.save(eq);
            String body = mockMvc.perform(post("/api/reports").header("Authorization", bearer(etuToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                {"roomId":%d,"equipmentId":%d,"category":"EQUIPEMENT","description":"Le stylet du tableau ne répond plus."}
                                """.formatted(room.getId(), eq.getId())))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            long id = Long.parseLong(body.replaceAll("(?s).*?\"id\":(\\d+).*", "$1"));

            mockMvc.perform(delete("/api/rooms/" + room.getId() + "/equipments/" + eq.getId())
                            .header("Authorization", bearer(staffToken)))
                    .andExpect(status().is2xxSuccessful());

            mockMvc.perform(get("/api/reports/" + id).header("Authorization", bearer(etuToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.equipmentId").doesNotExist())
                    .andExpect(jsonPath("$.equipmentName").value("Tableau interactif"));
            assertThat(reportRepository.findById(id).orElseThrow().getEquipment()).isNull();
        }
    }

    // =========================================================================
    @Nested
    @DisplayName("ADMIN — Utilisateurs, rôles et journal")
    class Admin {

        @Test
        @DisplayName("RM-AUTH-14 : seules les routes Admin acceptent l'Admin")
        void adminOnly() throws Exception {
            mockMvc.perform(get("/api/admin/users").header("Authorization", bearer(staffToken)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/admin/users").header("Authorization", bearer(adminToken))
                            .param("q", "s4.etu").param("role", "ETUDIANT").param("state", "ACTIF"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].email").value("s4.etu@etu.univ.fr"))
                    .andExpect(jsonPath("$.content[0].password").doesNotExist());
            mockMvc.perform(get("/api/admin/users/" + etudiant.getId()).header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.user.role").value("ETUDIANT"));
        }

        @Test
        @DisplayName("RM-AUTH-12 : l'Admin ne change pas son propre rôle → 409")
        void ownRole() throws Exception {
            mockMvc.perform(patch("/api/admin/users/" + admin.getId() + "/role").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"PERSONNEL\"}"))
                    .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Rôle inconnu → 400")
        void unknownRole() throws Exception {
            mockMvc.perform(patch("/api/admin/users/" + etudiant.getId() + "/role").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"SUPERADMIN\"}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("RM-AUTH-13 : après un changement de rôle, l'ancien token est refusé (401)")
        void roleChangeCutsSessions() throws Exception {
            mockMvc.perform(get("/api/user/profile").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isOk());

            mockMvc.perform(patch("/api/admin/users/" + etudiant.getId() + "/role").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"PROFESSEUR\",\"reason\":\"Erreur\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("PROFESSEUR"));

            // iat est à la seconde près : on place la coupure juste après pour que le token
            // créé dans la même seconde que le changement soit bien considéré comme antérieur
            User after = userRepository.findById(etudiant.getId()).orElseThrow();
            assertThat(after.getSessionsInvalidatedAt()).isNotNull();
            after.setSessionsInvalidatedAt(after.getSessionsInvalidatedAt().plusSeconds(2));
            userRepository.save(after);

            mockMvc.perform(get("/api/user/profile").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("RM-ADM-04 : compte désactivé → token refusé et connexion refusée (message générique)")
        void disableAccount() throws Exception {
            mockMvc.perform(patch("/api/admin/users/" + etudiant.getId() + "/disable").header("Authorization", bearer(adminToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Fin de scolarité\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enabled").value(false));

            mockMvc.perform(get("/api/user/profile").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"s4.etu@etu.univ.fr\",\"password\":\"Pass@12345\"}"))
                    .andExpect(status().isUnauthorized());

            // L'Admin ne se désactive pas lui-même
            mockMvc.perform(patch("/api/admin/users/" + admin.getId() + "/disable").header("Authorization", bearer(adminToken)))
                    .andExpect(status().isConflict());

            mockMvc.perform(patch("/api/admin/users/" + etudiant.getId() + "/enable").header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enabled").value(true));
        }

        @Test
        @DisplayName("RM-ADM-06 : déverrouiller un compte")
        void unlock() throws Exception {
            User u = userRepository.findById(etudiant.getId()).orElseThrow();
            u.setLocked(true);
            u.setFailedLoginAttempts(5);
            u.setLockedUntil(LocalDateTime.now().plusMinutes(10));
            userRepository.save(u);

            mockMvc.perform(get("/api/admin/users").header("Authorization", bearer(adminToken)).param("state", "VERROUILLE"))
                    .andExpect(jsonPath("$.content[*].email", hasItem("s4.etu@etu.univ.fr")));
            mockMvc.perform(patch("/api/admin/users/" + etudiant.getId() + "/unlock").header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.locked").value(false))
                    .andExpect(jsonPath("$.failedLoginAttempts").value(0));
        }

        @Test
        @DisplayName("RM-ADM-02 : lien de réinitialisation envoyé")
        void resetLink() throws Exception {
            mockMvc.perform(post("/api/admin/users/" + etudiant.getId() + "/reset-password-link")
                            .header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message", containsString("30 minutes")));
        }

        @Test
        @DisplayName("RM-LOG-01/03 : journal filtré et export CSV")
        void auditLog() throws Exception {
            mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", bearer(adminToken))
                            .param("outcome", "SUCCESS").param("from", "2020-01-01").param("to", "2099-12-31"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isArray());
            mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", bearer(adminToken))
                            .param("from", "2026-12-31").param("to", "2026-01-01"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/admin/audit-logs/export").header("Authorization", bearer(adminToken)))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition", containsString("journal_securite.csv")))
                    .andExpect(content().string(containsString("Événement")));
            mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", bearer(etuToken)))
                    .andExpect(status().isForbidden());
        }
    }
}
