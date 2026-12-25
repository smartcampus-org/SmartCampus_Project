package com.smartcampus.smartcampus.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;

/**
 * RM-SEC-05 — Transmet l'adresse IP du client aux tâches {@code @Async} (journal d'audit).
 * Spring Boot applique ce décorateur à son exécuteur de tâches.
 */
@Configuration
public class AsyncConfig {

    @Bean
    public TaskDecorator clientIpTaskDecorator() {
        return task -> {
            String ip = ClientIpContext.current();   // thread de la requête
            return () -> ClientIpContext.runWith(ip, task);
        };
    }
}
