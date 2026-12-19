
package com.smartcampus.smartcampus.config;

import com.smartcampus.smartcampus.entity.*;
import com.smartcampus.smartcampus.repository.*;

import com.smartcampus.smartcampus.service.MainAdminService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;

@Configuration
public class DataInitializer {

    @Bean
    public CommandLineRunner initializeData(
            RoleRepository roleRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            BuildingRepository buildingRepository,
            RoomRepository roomRepository,
            BookingRepository bookingRepository,
            MainAdminService mainAdminService,
            @Value("${app.demo-data.enabled:true}") boolean demoDataEnabled
    ) {

        return args -> {

            // Initialisation des rôles
            createRoleIfNotExists(roleRepository, "ETUDIANT");
            createRoleIfNotExists(roleRepository, "PROFESSEUR");
            createRoleIfNotExists(roleRepository, "PERSONNEL");
            createRoleIfNotExists(roleRepository, "ADMIN");

            // Sprint 5 — D6 : compte Administrateur principal (APP_ADMIN_EMAIL / APP_ADMIN_PASSWORD)
            mainAdminService.ensureMainAdmin();

            // D1 — OCCUPEE n'est plus enregistré (migration, utile aussi en production)
            migrateStoredOccupiedRooms(roomRepository);

            // Sprint 5 — En production (APP_DEMO_DATA=false) : ni comptes de test, ni données de démonstration
            if (!demoDataEnabled) return;

            // Création des comptes de test
            createAdminIfNotExists(userRepository, roleRepository, passwordEncoder);
            createEtudiantIfNotExists(userRepository, roleRepository, passwordEncoder);
            createPersonnelIfNotExists(userRepository, roleRepository, passwordEncoder);
            createProfesseurIfNotExists(userRepository, roleRepository, passwordEncoder);

            // BACKEND 1 — Données de démonstration : bâtiments + salles
            initBuildingsAndRooms(buildingRepository, roomRepository);

            // SC-124 — Données de démonstration : réservations
            initBookings(bookingRepository, userRepository, roomRepository);
        };
    }

    private void createRoleIfNotExists(RoleRepository roleRepository, String roleName) {
        if (roleRepository.findByName(roleName).isEmpty()) {
            Role role = new Role();
            role.setName(roleName);
            roleRepository.save(role);
        }
    }

    private void createAdminIfNotExists(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder
    ) {
        String adminEmail = "admin@smartcampus.ma";
        if (userRepository.findByEmail(adminEmail).isPresent()) return;

        Role adminRole = roleRepository.findByName("ADMIN")
                .orElseThrow(() -> new IllegalStateException("Le rôle ADMIN n'existe pas"));

        User admin = new User();
        admin.setFirstName("Admin");
        admin.setLastName("SmartCampus");
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode("Admin@12345"));
        admin.setRole(adminRole);
        admin.setEnabled(true);
        admin.setLocked(false);
        admin.setFailedLoginAttempts(0);
        userRepository.save(admin);
    }

    private void createEtudiantIfNotExists(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder) {

        String email = "etudiant@smartcampus.ma";
        if (userRepository.findByEmail(email).isPresent()) return;

        Role etudiantRole = roleRepository.findByName("ETUDIANT")
                .orElseThrow(() -> new RuntimeException("Rôle ETUDIANT introuvable"));

        User etudiant = new User();
        etudiant.setFirstName("Test");
        etudiant.setLastName("Etudiant");
        etudiant.setEmail(email);
        etudiant.setPassword(passwordEncoder.encode("Etudiant@12345"));
        etudiant.setRole(etudiantRole);
        etudiant.setEnabled(true);
        etudiant.setLocked(false);
        etudiant.setFailedLoginAttempts(0);
        userRepository.save(etudiant);
    }

    private void createPersonnelIfNotExists(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder) {

        String email = "personnel@smartcampus.ma";
        if (userRepository.findByEmail(email).isPresent()) return;

        Role role = roleRepository.findByName("PERSONNEL")
                .orElseThrow(() -> new RuntimeException("Rôle PERSONNEL introuvable"));

        User user = new User();
        user.setFirstName("Test");
        user.setLastName("Personnel");
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode("Personnel@12345"));
        user.setRole(role);
        user.setEnabled(true);
        user.setLocked(false);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);
    }

    private void createProfesseurIfNotExists(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder) {

        String email = "professeur@smartcampus.ma";
        if (userRepository.findByEmail(email).isPresent()) return;

        Role role = roleRepository.findByName("PROFESSEUR")
                .orElseThrow(() -> new RuntimeException("Rôle PROFESSEUR introuvable"));

        User user = new User();
        user.setFirstName("Test");
        user.setLastName("Professeur");
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode("Professeur@12345"));
        user.setRole(role);
        user.setEnabled(true);
        user.setLocked(false);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);
    }

    // -------------------------------------------------------------------------
    // BACKEND 1 — Données de démonstration
    // -------------------------------------------------------------------------

    private void initBuildingsAndRooms(
            BuildingRepository buildingRepository,
            RoomRepository roomRepository) {

        if (buildingRepository.count() > 0) return; // déjà initialisé

        // Bâtiment A
        Building batA = new Building();
        batA.setName("Bâtiment A");
        batA.setAddress("Campus principal, aile nord");
        batA.setFloors(3);
        buildingRepository.save(batA);

        // Bâtiment B
        Building batB = new Building();
        batB.setName("Bâtiment B");
        batB.setAddress("Campus principal, aile sud");
        batB.setFloors(2);
        buildingRepository.save(batB);

        // Salles du Bâtiment A
        createRoom(roomRepository, "A101", "Amphithéâtre 1",  batA, 0, 200, RoomType.AMPHITHEATRE, RoomStatus.DISPONIBLE);
        createRoom(roomRepository, "A201", "Salle de cours 1", batA, 1, 40,  RoomType.SALLE_COURS,  RoomStatus.DISPONIBLE);
        createRoom(roomRepository, "A202", "Labo Informatique", batA, 1, 30, RoomType.LABORATOIRE,  RoomStatus.DISPONIBLE);
        createRoom(roomRepository, "A301", "Salle TP Réseaux", batA, 2, 25,  RoomType.SALLE_TP,     RoomStatus.EN_MAINTENANCE);

        // Salles du Bâtiment B
        createRoom(roomRepository, "B101", "Salle de réunion", batB, 0, 20, RoomType.SALLE_REUNION, RoomStatus.DISPONIBLE);
        createRoom(roomRepository, "B201", "Salle de cours 2", batB, 1, 35, RoomType.SALLE_COURS,   RoomStatus.DISPONIBLE);
    }

    private void migrateStoredOccupiedRooms(RoomRepository roomRepository) {
        for (Room room : roomRepository.findByStatus(RoomStatus.OCCUPEE)) {
            room.setStatus(RoomStatus.DISPONIBLE);
            roomRepository.save(room);
        }
    }

    private void createRoom(
            RoomRepository roomRepository,
            String number, String name,
            Building building,
            int floor, int capacity,
            RoomType type, RoomStatus status) {

        if (roomRepository.existsByRoomNumberAndBuildingId(number, building.getId())) return;

        Room room = new Room();
        room.setRoomNumber(number);
        room.setName(name);
        room.setBuilding(building);
        room.setFloor(floor);
        room.setCapacity(capacity);
        room.setType(type);
        room.setStatus(status);
        roomRepository.save(room);
    }

    // -------------------------------------------------------------------------
    // SC-124 — Données de démonstration : réservations
    // -------------------------------------------------------------------------

    private void initBookings(
            BookingRepository bookingRepository,
            UserRepository userRepository,
            RoomRepository roomRepository) {

        if (bookingRepository.count() > 0) return; // déjà initialisé

        User etudiant = userRepository.findByEmail("etudiant@smartcampus.ma").orElse(null);
        User professeur = userRepository.findByEmail("professeur@smartcampus.ma").orElse(null);

        if (etudiant == null || roomRepository.count() == 0) return;

        Room room1 = roomRepository.findAll().stream()
                .filter(r -> "A201".equals(r.getRoomNumber())).findFirst().orElse(null);
        Room room2 = roomRepository.findAll().stream()
                .filter(r -> "A202".equals(r.getRoomNumber())).findFirst().orElse(null);
        Room room3 = roomRepository.findAll().stream()
                .filter(r -> "B101".equals(r.getRoomNumber())).findFirst().orElse(null);

        LocalDateTime now = LocalDateTime.now();

        // Réservations passées de l'étudiant
        if (room1 != null) {
            createBooking(bookingRepository, etudiant, room1,
                    now.minusDays(10).withHour(9).withMinute(0),
                    now.minusDays(10).withHour(11).withMinute(0),
                    BookingStatus.CONFIRMEE, "Travaux dirigés en groupe");

            createBooking(bookingRepository, etudiant, room1,
                    now.minusDays(5).withHour(14).withMinute(0),
                    now.minusDays(5).withHour(16).withMinute(0),
                    BookingStatus.ANNULEE, "Projet de fin d'année");
        }

        // Réservations futures de l'étudiant
        if (room2 != null) {
            createBooking(bookingRepository, etudiant, room2,
                    now.plusDays(2).withHour(10).withMinute(0),
                    now.plusDays(2).withHour(12).withMinute(0),
                    BookingStatus.EN_ATTENTE, "Révision algorithmique");

            createBooking(bookingRepository, etudiant, room2,
                    now.plusDays(7).withHour(14).withMinute(0),
                    now.plusDays(7).withHour(17).withMinute(0),
                    BookingStatus.CONFIRMEE, "TP bases de données");
        }

        if (room3 != null) {
            createBooking(bookingRepository, etudiant, room3,
                    now.plusDays(14).withHour(9).withMinute(0),
                    now.plusDays(14).withHour(10).withMinute(30),
                    BookingStatus.EN_ATTENTE, "Réunion de projet");
        }

        // Réservation du professeur (pour tester l'isolation)
        if (professeur != null && room1 != null) {
            createBooking(bookingRepository, professeur, room1,
                    now.plusDays(3).withHour(8).withMinute(0),
                    now.plusDays(3).withHour(10).withMinute(0),
                    BookingStatus.CONFIRMEE, "Cours Algorithmique S3");
        }
    }

    private void createBooking(
            BookingRepository bookingRepository,
            User user, Room room,
            LocalDateTime start, LocalDateTime end,
            BookingStatus status, String reason) {

        Booking booking = new Booking();
        booking.setUser(user);
        booking.setRoom(room);
        booking.setStartTime(start);
        booking.setEndTime(end);
        booking.setStatus(status);
        booking.setReason(reason);
        bookingRepository.save(booking);
    }
}
