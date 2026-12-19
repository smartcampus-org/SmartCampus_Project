package com.smartcampus.smartcampus.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Sprint 5 — RM-PARAM — Paramètre de l'application modifié par l'Administrateur.
 * <p>
 * Seules les valeurs <em>modifiées</em> sont enregistrées : un paramètre absent de la table
 * garde sa valeur par défaut, lue dans {@code application.properties}.
 */
@Entity
@Table(name = "app_settings")
@Getter
@Setter
@NoArgsConstructor
public class AppSetting {

    @Id
    @Column(name = "setting_key", length = 80)
    private String key;

    @Column(name = "setting_value", nullable = false, length = 2000)
    private String value;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** Email de l'Administrateur qui a fait la dernière modification. */
    @Column(name = "updated_by", length = 150)
    private String updatedBy;
}
