package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.repository.*;
import com.smartcampus.smartcampus.service.JwtService;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * BACKEND 8 — Tests d'intégration des endpoints Salles.
 * Utilise H2 en mémoire (profil "test").
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("RoomController — Tests d'intégration")
class RoomControllerIntegrationTest {

    @Autowired private MockMvc              mockMvc;
    @Autowired private RoomRepository       roomRepository;
    @Autowired private BuildingRepository   buildingRepository;
    @Autowired private RoleRepository       roleRepository;
    @Autowired private UserRepository       userRepository;
    @Autowired private PasswordEncoder      passwordEncoder;
    @Autowired private JwtService           jwtService;

    private String adminToken;
    private String etudiantToken;
    private Building building;
    private Room     testRoom;

    @BeforeEach
    void setUp() {
        // Rôles
        // D7 — le catalogue est géré par le PERSONNEL (plus par l'Administrateur)
        Role adminRole = roleRepository.findByName("PERSONNEL").orElseGet(() -> {
            Role r = new Role(); r.setName("PERSONNEL"); return roleRepository.save(r);
        });
        Role etudiantRole = roleRepository.findByName("ETUDIANT").orElseGet(() -> {
            Role r = new Role(); r.setName("ETUDIANT"); return roleRepository.save(r);
        });

        // Utilisateurs
        User admin = buildUser("room.admin@smartcampus.ma", adminRole);
        User etudiant = buildUser("room.etudiant@smartcampus.ma", etudiantRole);

        adminToken    = jwtService.generateToken(admin);
        etudiantToken = jwtService.generateToken(etudiant);

        // Bâtiment de test
        building = new Building();
        building.setName("Test Building");
        building.setFloors(2);
        buildingRepository.save(building);

        // Salle de test
        testRoom = new Room();
        testRoom.setRoomNumber("T101");
        testRoom.setName("Test Room");
        testRoom.setBuilding(building);
        testRoom.setFloor(0);
        testRoom.setCapacity(30);
        testRoom.setType(RoomType.SALLE_COURS);
        testRoom.setStatus(RoomStatus.DISPONIBLE);
        roomRepository.save(testRoom);
    }

    private User buildUser(String email, Role role) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            User u = new User();
            u.setFirstName("Test");
            u.setLastName("User");
            u.setEmail(email);
            u.setPassword(passwordEncoder.encode("Pass@12345"));
            u.setRole(role);
            u.setEnabled(true);
            u.setLocked(false);
            u.setFailedLoginAttempts(0);
            return userRepository.save(u);
        });
    }

    // =========================================================================
    // GET /api/rooms — liste paginée
    // =========================================================================

    @Test
    @DisplayName("BACKEND 2 : GET /api/rooms → 200 + contenu paginé")
    void findAll_authenticated_returns200() throws Exception {
        mockMvc.perform(get("/api/rooms")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    @DisplayName("BACKEND 7 : GET /api/rooms sans token → 403")
    void findAll_noToken_returns403() throws Exception {
        mockMvc.perform(get("/api/rooms"))
                .andExpect(status().isForbidden());
    }

    // =========================================================================
    // GET /api/rooms/{id}
    // =========================================================================

    @Test
    @DisplayName("BACKEND 2 : GET /api/rooms/{id} → 200 + détail")
    void findById_existing_returns200() throws Exception {
        mockMvc.perform(get("/api/rooms/" + testRoom.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomNumber").value("T101"))
                .andExpect(jsonPath("$.status").value("DISPONIBLE"))
                .andExpect(jsonPath("$.equipments").isArray());
    }

    @Test
    @DisplayName("BACKEND 2 : GET /api/rooms/{id} inexistant → 404")
    void findById_notFound_returns404() throws Exception {
        mockMvc.perform(get("/api/rooms/99999")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("99999")));
    }

    // =========================================================================
    // GET /api/rooms/search
    // =========================================================================

    @Test
    @DisplayName("BACKEND 2 : GET /api/rooms/search?keyword=T101 → résultat trouvé")
    void search_byKeyword_returnsResult() throws Exception {
        mockMvc.perform(get("/api/rooms/search")
                        .param("keyword", "T101")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].roomNumber").value("T101"));
    }

    @Test
    @DisplayName("BACKEND 2 : GET /api/rooms/search?status=DESACTIVEE → liste vide pour admin")
    void search_noMatch_returnsEmpty() throws Exception {
        mockMvc.perform(get("/api/rooms/search")
                        .param("status", "DESACTIVEE")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    // =========================================================================
    // POST /api/rooms — création
    // =========================================================================

    @Test
    @DisplayName("BACKEND 3 : POST /api/rooms (ADMIN) → 201")
    void create_asAdmin_returns201() throws Exception {
        String body = """
                {
                  "roomNumber": "T201",
                  "name": "New Room",
                  "buildingId": %d,
                  "floor": 1,
                  "capacity": 50,
                  "type": "SALLE_COURS",
                  "status": "DISPONIBLE"
                }
                """.formatted(building.getId());

        mockMvc.perform(post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roomNumber").value("T201"))
                .andExpect(jsonPath("$.type").value("SALLE_COURS"));
    }

    @Test
    @DisplayName("BACKEND 3 : POST /api/rooms (ETUDIANT) → 403")
    void create_asEtudiant_returns403() throws Exception {
        String body = """
                {
                  "roomNumber": "T999",
                  "buildingId": %d,
                  "floor": 0,
                  "capacity": 30,
                  "type": "SALLE_COURS"
                }
                """.formatted(building.getId());

        mockMvc.perform(post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer " + etudiantToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("BACKEND 3 : POST /api/rooms doublon → 409")
    void create_duplicateNumber_returns409() throws Exception {
        String body = """
                {
                  "roomNumber": "T101",
                  "buildingId": %d,
                  "floor": 0,
                  "capacity": 30,
                  "type": "SALLE_COURS"
                }
                """.formatted(building.getId());

        mockMvc.perform(post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
    }

    // =========================================================================
    // PUT /api/rooms/{id} — modification
    // =========================================================================

    @Test
    @DisplayName("BACKEND 3 : PUT /api/rooms/{id} → 200 mise à jour")
    void update_valid_returns200() throws Exception {
        String body = """
                {
                  "roomNumber": "T101",
                  "name": "Salle modifiée",
                  "buildingId": %d,
                  "floor": 0,
                  "capacity": 60,
                  "type": "SALLE_COURS"
                }
                """.formatted(building.getId());

        mockMvc.perform(put("/api/rooms/" + testRoom.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(60))
                .andExpect(jsonPath("$.name").value("Salle modifiée"));
    }

    // =========================================================================
    // DELETE /api/rooms/{id}
    // =========================================================================

    @Test
    @DisplayName("BACKEND 3 / RM-ROOM-09 : DELETE /api/rooms/{id} → 200, la salle est désactivée (pas supprimée)")
    void delete_existing_returns200() throws Exception {
        mockMvc.perform(delete("/api/rooms/" + testRoom.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Salle désactivée avec succès"));
    }

    // =========================================================================
    // PATCH /api/rooms/{id}/status — changement de statut
    // =========================================================================

    @Test
    @DisplayName("BACKEND 5 : PATCH /api/rooms/{id}/status → 200 + nouveau statut")
    void changeStatus_valid_returns200() throws Exception {
        String body = """
                {
                  "newStatus": "EN_MAINTENANCE",
                  "reason": "Travaux de peinture"
                }
                """;

        mockMvc.perform(patch("/api/rooms/" + testRoom.getId() + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_MAINTENANCE"));
    }

    // =========================================================================
    // GET /api/rooms/{id}/status-history
    // =========================================================================

    @Test
    @DisplayName("BACKEND 5 : GET /api/rooms/{id}/status-history → 200 + liste paginée")
    void getStatusHistory_returns200() throws Exception {
        mockMvc.perform(get("/api/rooms/" + testRoom.getId() + "/status-history")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    // =========================================================================
    // GET /api/rooms/export — CSV
    // =========================================================================

    @Test
    @DisplayName("BACKEND 6 : GET /api/rooms/export → 200 + CSV")
    void exportCsv_returns200WithCsvContent() throws Exception {
        mockMvc.perform(get("/api/rooms/export")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        containsString("smartcampus_rooms.csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"));
    }

    // =========================================================================
    // RM-ROOM-06 — Salle DESACTIVEE invisible pour l'étudiant
    // =========================================================================

    @Test
    @DisplayName("RM-ROOM-06 : GET /api/rooms/{id} salle DESACTIVEE → 404 pour étudiant")
    void findById_desactiveeSalle_returns404ForEtudiant() throws Exception {
        // Mettre la salle de test en DESACTIVEE
        testRoom.setStatus(RoomStatus.DESACTIVEE);
        roomRepository.save(testRoom);

        mockMvc.perform(get("/api/rooms/" + testRoom.getId())
                        .header("Authorization", "Bearer " + etudiantToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("RM-ROOM-06 : GET /api/rooms/{id} salle DESACTIVEE → 200 pour admin")
    void findById_desactiveeSalle_returns200ForAdmin() throws Exception {
        testRoom.setStatus(RoomStatus.DESACTIVEE);
        roomRepository.save(testRoom);

        mockMvc.perform(get("/api/rooms/" + testRoom.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DESACTIVEE"));
    }

    @Test
    @DisplayName("RM-ROOM-06 : GET /api/rooms (liste) → salle DESACTIVEE absente pour étudiant")
    void findAll_desactiveeSalle_notVisibleForEtudiant() throws Exception {
        testRoom.setStatus(RoomStatus.DESACTIVEE);
        roomRepository.save(testRoom);

        mockMvc.perform(get("/api/rooms")
                        .header("Authorization", "Bearer " + etudiantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.status == 'DESACTIVEE')]").isEmpty());
    }

    @Test
    @DisplayName("RM-ROOM-06 : GET /api/rooms/search?status=DESACTIVEE → page vide pour étudiant")
    void search_desactiveeStatus_returnsEmptyForEtudiant() throws Exception {
        testRoom.setStatus(RoomStatus.DESACTIVEE);
        roomRepository.save(testRoom);

        mockMvc.perform(get("/api/rooms/search")
                        .param("status", "DESACTIVEE")
                        .header("Authorization", "Bearer " + etudiantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    // =========================================================================
    // Décisions D1, D7, D10
    // =========================================================================

    private String realAdminToken() {
        Role role = roleRepository.findByName("ADMIN").orElseGet(() -> {
            Role r = new Role(); r.setName("ADMIN"); return roleRepository.save(r);
        });
        return jwtService.generateToken(buildUser("room.realadmin@smartcampus.ma", role));
    }

    @Test
    @DisplayName("D10 : GET /api/rooms/{id} salle EN_MAINTENANCE → 200 pour étudiant (visible)")
    void findById_maintenance_visibleForEtudiant() throws Exception {
        testRoom.setStatus(RoomStatus.EN_MAINTENANCE);
        roomRepository.save(testRoom);

        mockMvc.perform(get("/api/rooms/" + testRoom.getId())
                        .header("Authorization", "Bearer " + etudiantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_MAINTENANCE"));
    }

    @Test
    @DisplayName("D7 : POST /api/rooms par l'Administrateur → 403")
    void create_byAdmin_returns403() throws Exception {
        String body = """
                {"roomNumber":"X999","buildingId":%d,"floor":0,"capacity":10,"type":"SALLE_COURS"}
                """.formatted(building.getId());
        mockMvc.perform(post("/api/rooms")
                        .header("Authorization", "Bearer " + realAdminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("D7 : POST /api/bookings par l'Administrateur → 403")
    void booking_byAdmin_returns403() throws Exception {
        String body = """
                {"roomId":%d,"startTime":"2099-01-10T10:00:00","endTime":"2099-01-10T12:00:00"}
                """.formatted(testRoom.getId());
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + realAdminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("D3 : GET /api/bookings/pending par un étudiant → 403")
    void pending_byEtudiant_returns403() throws Exception {
        mockMvc.perform(get("/api/bookings/pending")
                        .header("Authorization", "Bearer " + etudiantToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("D1 : PATCH status vers OCCUPEE → 409 (calculé, jamais saisi)")
    void changeStatus_toOccupee_returns409() throws Exception {
        mockMvc.perform(patch("/api/rooms/" + testRoom.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newStatus\":\"OCCUPEE\"}"))
                .andExpect(status().isConflict());
    }
}
