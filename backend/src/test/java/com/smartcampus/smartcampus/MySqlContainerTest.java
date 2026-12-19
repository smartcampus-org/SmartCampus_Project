package com.smartcampus.smartcampus;

import com.smartcampus.smartcampus.repository.RoleRepository;
import com.smartcampus.smartcampus.repository.RoomRepository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Sprint 5 — Tests sur un vrai MySQL 8.4 (la version de production), avec Testcontainers.
 * <p>
 * Vérifie que le schéma créé par Hibernate ({@code ddl-auto=update}), les requêtes JPQL des
 * sprints 3 à 5 et les données de démonstration fonctionnent sur MySQL, pas seulement sur H2.
 * <b>Ignoré automatiquement quand Docker n'est pas disponible</b> (poste sans Docker) ;
 * il tourne dans Jenkins, où Docker est présent.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "jwt.secret=dGVzdC1zZWNyZXQta2V5LWZvci11bml0LXRlc3RzLTMyY2hhcnMh",
        "spring.jpa.show-sql=false",
        "logging.level.org.hibernate.SQL=WARN",
        "logging.level.org.hibernate.orm.jdbc.bind=WARN"
})
@AutoConfigureMockMvc
@DisplayName("MySQL 8.4 — démarrage, schéma et parcours principal (Testcontainers)")
class MySqlContainerTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired private MockMvc        mockMvc;
    @Autowired private RoleRepository roleRepository;
    @Autowired private RoomRepository roomRepository;

    @Test
    @DisplayName("Le contexte démarre sur MySQL avec les rôles et les salles de démonstration")
    void startsOnMySql() {
        assertThat(roleRepository.findByName("ADMIN")).isPresent();
        assertThat(roomRepository.count()).isGreaterThan(0);
    }

    @Test
    @DisplayName("Connexion, statistiques et tableau de bord Admin sur MySQL (requêtes agrégées)")
    void adminFlowOnMySql() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@smartcampus.ma\",\"password\":\"Admin@12345\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = body.replaceAll("(?s).*\"accessToken\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupancy.rooms").isNumber());
        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/settings").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Vue du jour du Personnel sur MySQL")
    void staffDashboardOnMySql() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"personnel@smartcampus.ma\",\"password\":\"Personnel@12345\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = body.replaceAll("(?s).*\"accessToken\":\"([^\"]+)\".*", "$1");
        mockMvc.perform(get("/api/personnel/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }
}
