package com.smartcampus.smartcampus.repository;

import com.smartcampus.smartcampus.entity.AppSetting;
import org.springframework.data.jpa.repository.JpaRepository;

/** Sprint 5 — RM-PARAM — Paramètres modifiés par l'Administrateur. */
public interface AppSettingRepository extends JpaRepository<AppSetting, String> {
}
