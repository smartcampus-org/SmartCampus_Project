package com.smartcampus.smartcampus;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync       // SC-94 — Active l'exécution asynchrone pour le journal d'audit
@EnableScheduling  // SC-123 — Active le scheduler DISPONIBLE → OCCUPEE automatique
public class SmartcampusApplication {

	public static void main(String[] args) {
		SpringApplication.run(SmartcampusApplication.class, args);
	}
}
