package com.smartcampus.smartcampus.security.revocation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Sprint 5 — Choix du stockage des JWT révoqués : {@code app.token-blacklist.store=memory|redis}
 * (variable {@code APP_TOKEN_BLACKLIST_STORE}). Redis se configure avec
 * {@code spring.data.redis.host/port/password} ({@code REDIS_HOST}, {@code REDIS_PORT}, {@code REDIS_PASSWORD}).
 */
@Configuration
public class RevokedTokenStoreConfig {

    private static final Logger log = LoggerFactory.getLogger(RevokedTokenStoreConfig.class);

    @Bean
    public RevokedTokenStore revokedTokenStore(@Value("${app.token-blacklist.store:memory}") String store,
                                               ObjectProvider<StringRedisTemplate> redis) {
        if ("redis".equalsIgnoreCase(store.trim())) {
            StringRedisTemplate template = redis.getIfAvailable();
            if (template == null) {
                throw new IllegalStateException("app.token-blacklist.store=redis mais Redis n'est pas configuré.");
            }
            log.info("JWT révoqués : stockage Redis");
            return new RedisRevokedTokenStore(template);
        }
        if (!"memory".equalsIgnoreCase(store.trim())) {
            throw new IllegalStateException("app.token-blacklist.store doit valoir memory ou redis : " + store);
        }
        log.info("JWT révoqués : stockage en mémoire (une seule instance, perdu au redémarrage)");
        return new InMemoryRevokedTokenStore();
    }
}
