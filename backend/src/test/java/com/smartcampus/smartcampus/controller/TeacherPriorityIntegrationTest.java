package com.smartcampus.smartcampus.controller;

import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.repository.*;
import com.smartcampus.smartcampus.service.JwtService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Priorité enseignant — parcours complet par l'API, sans transaction de test englobante
 * (chaque requête valide sa propre transaction, comme en production).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Priorité enseignant — parcours complet")
class TeacherPriorityIntegrationTest {

    @Autowired private MockMvc            mockMvc;
    @Autowired private RoleRepository     roleRepository;
    @Autowired private UserRepository     userRepository;
    @Autowired private RoomRepository     roomRepository;
    @Autowired private BuildingRepository buildingRepository;
    @Autowired private BookingRepository  bookingRepository;
    @Autowired private PasswordEncoder    passwordEncoder;
    @Autowired private JwtService         jwtService;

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

    private static String body(Long roomId, LocalDateTime start, LocalDateTime end) {
        return "{\"roomId\":" + roomId + ",\"startTime\":\"" + start + "\",\"endTime\":\"" + end + "\",\"reason\":\"Test\"}";
    }

    @Test
    @DisplayName("Le professeur réserve le créneau d'une demande étudiante : la demande passe REFUSEE en base")
    void professorBooking_refusesPendingStudentRequest() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        User etu  = user("tp" + tag + "@etu.univ.fr", "ETUDIANT");
        User prof = user("prof.tp" + tag + "@univ.fr", "PROFESSEUR");

        Building b = new Building();
        b.setName("Bâtiment TP " + tag);
        b.setFloors(1);
        buildingRepository.save(b);
        Room room = new Room();
        room.setRoomNumber("TP" + tag);
        room.setName("Salle priorité");
        room.setBuilding(b);
        room.setFloor(0);
        room.setCapacity(20);
        room.setType(RoomType.SALLE_COURS);
        room.setStatus(RoomStatus.DISPONIBLE);
        roomRepository.save(room);

        LocalDateTime start = LocalDateTime.now().plusDays(2).withHour(10).truncatedTo(ChronoUnit.HOURS);

        mockMvc.perform(post("/api/bookings").header("Authorization", "Bearer " + jwtService.generateToken(etu))
                        .contentType(MediaType.APPLICATION_JSON).content(body(room.getId(), start, start.plusHours(2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("EN_ATTENTE"));

        // Créneau qui chevauche partiellement la demande
        mockMvc.perform(post("/api/bookings").header("Authorization", "Bearer " + jwtService.generateToken(prof))
                        .contentType(MediaType.APPLICATION_JSON).content(body(room.getId(), start.plusHours(1), start.plusHours(3))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMEE"));

        assertThat(bookingRepository.findAll().stream()
                .filter(x -> x.getRoom().getId().equals(room.getId()) && x.getUser().getId().equals(etu.getId()))
                .map(Booking::getStatus))
                .containsExactly(BookingStatus.REFUSEE);

        mockMvc.perform(get("/api/bookings/my").header("Authorization", "Bearer " + jwtService.generateToken(etu)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("REFUSEE"));
    }
}
