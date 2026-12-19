package com.smartcampus.smartcampus.service;

import com.smartcampus.smartcampus.config.SettingKey;
import com.smartcampus.smartcampus.dto.SettingResponse;
import com.smartcampus.smartcampus.dto.SettingsUpdateRequest;
import com.smartcampus.smartcampus.entity.AppSetting;
import com.smartcampus.smartcampus.entity.AuditLog;
import com.smartcampus.smartcampus.repository.AppSettingRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.env.MockEnvironment;

import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("SettingsService — Sprint 5 RM-PARAM")
class SettingsServiceTest {

    @Mock private AppSettingRepository repository;
    @Mock private AuditService         auditService;

    private final Map<String, AppSetting> db = new HashMap<>();
    private SettingsService service;

    @BeforeEach
    void setUp() {
        MockEnvironment env = new MockEnvironment().withProperty("app.booking.pending-max-hours", "24");
        service = new SettingsService(repository, env, auditService);
        when(repository.findAll()).thenAnswer(inv -> new ArrayList<>(db.values()));
        when(repository.save(any(AppSetting.class))).thenAnswer(inv -> {
            AppSetting s = inv.getArgument(0);
            db.put(s.getKey(), s);
            return s;
        });
        doAnswer(inv -> db.remove((String) inv.getArgument(0))).when(repository).deleteById(anyString());
    }

    private SettingsUpdateRequest req(String key, String value) {
        Map<String, String> m = new HashMap<>();
        m.put(key, value);
        return new SettingsUpdateRequest(m, "Rentrée");
    }

    @Test
    @DisplayName("Sans réglage : valeurs par défaut des propriétés")
    void defaults() {
        assertThat(service.getLong(SettingKey.BOOKING_PENDING_MAX_HOURS)).isEqualTo(24);
        assertThat(service.getLong(SettingKey.QUOTA_STUDENT_MAX_PENDING)).isEqualTo(3);
        assertThat(service.emailDomains()).containsEntry("etu.univ.fr", "ETUDIANT").hasSize(4);
        assertThat(service.findAll()).hasSize(SettingKey.values().length)
                .allMatch(s -> !s.modified());
    }

    @Test
    @DisplayName("RM-PARAM-02/03 : nouvelle valeur enregistrée, appliquée et journalisée (avant/après)")
    void update_savesAndAudits() {
        List<SettingResponse> res = service.update(req("booking.pending-max-hours", "12"), "root@admin.univ.fr");

        assertThat(service.getLong(SettingKey.BOOKING_PENDING_MAX_HOURS)).isEqualTo(12);
        assertThat(res.stream().filter(s -> s.key().equals("booking.pending-max-hours")).findFirst().orElseThrow())
                .satisfies(s -> {
                    assertThat(s.modified()).isTrue();
                    assertThat(s.updatedBy()).isEqualTo("root@admin.univ.fr");
                });
        verify(auditService).log(eq(AuditLog.SETTINGS_CHANGE), eq("root@admin.univ.fr"), contains("Rentrée"),
                eq(AuditLog.SUCCESS), eq("booking.pending-max-hours=24"), eq("booking.pending-max-hours=12"));
    }

    @Test
    @DisplayName("RM-PARAM-02 : hors bornes ou non numérique → 400, rien n'est enregistré (tout ou rien)")
    void update_invalid_nothingSaved() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("quota.max-booking-hours", "6");
        m.put("booking.pending-max-hours", "500");
        assertThatThrownBy(() -> service.update(new SettingsUpdateRequest(m, null), "a@admin.univ.fr"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("entre 1 et 168");
        assertThatThrownBy(() -> service.update(req("quota.max-booking-hours", "deux"), "a@admin.univ.fr"))
                .hasMessageContaining("nombre entier");
        assertThatThrownBy(() -> service.update(req("inconnu", "1"), "a@admin.univ.fr"))
                .hasMessageContaining("Paramètre inconnu");
        verify(repository, never()).save(any());
        verify(auditService, never()).log(anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("RM-PARAM-04 : une valeur vide remet la valeur par défaut")
    void update_empty_resets() {
        service.update(req("quota.student-max-pending", "5"), "a@admin.univ.fr");
        service.update(req("quota.student-max-pending", ""), "a@admin.univ.fr");
        assertThat(db).doesNotContainKey("quota.student-max-pending");
        assertThat(service.getLong(SettingKey.QUOTA_STUDENT_MAX_PENDING)).isEqualTo(3);
    }

    @Test
    @DisplayName("Domaines : format domaine=RÔLE, mis en forme ; erreurs explicites")
    void domains() {
        service.update(req("registration.email-domains", "@ETU.univ.fr = etudiant\nstaff.campus.ma=PERSONNEL"),
                "a@admin.univ.fr");
        assertThat(service.emailDomains())
                .containsExactly(Map.entry("etu.univ.fr", "ETUDIANT"), Map.entry("staff.campus.ma", "PERSONNEL"));
        assertThat(db.get("registration.email-domains").getValue())
                .isEqualTo("etu.univ.fr=ETUDIANT,staff.campus.ma=PERSONNEL");

        assertThatThrownBy(() -> SettingsService.parseDomains("gmail"))
                .hasMessageContaining("Format attendu");
        assertThatThrownBy(() -> SettingsService.parseDomains("bad_domain=ETUDIANT"))
                .hasMessageContaining("Domaine invalide");
        assertThatThrownBy(() -> SettingsService.parseDomains("univ.fr=DOYEN"))
                .hasMessageContaining("Rôle inconnu");
        assertThatThrownBy(() -> SettingsService.parseDomains("univ.fr=ADMIN,univ.fr=ETUDIANT"))
                .hasMessageContaining("deux fois");
        assertThatThrownBy(() -> SettingsService.parseDomains(" , "))
                .hasMessageContaining("au moins un domaine");
    }

    @Test
    @DisplayName("Une valeur identique ne crée pas d'entrée de journal")
    void update_sameValue_noAudit() {
        service.update(req("booking.pending-max-hours", "24"), "a@admin.univ.fr");
        verify(auditService, never()).log(anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
        assertThat(db).isEmpty();
    }
}
