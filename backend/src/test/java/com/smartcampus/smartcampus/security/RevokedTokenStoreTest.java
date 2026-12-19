package com.smartcampus.smartcampus.security;

import com.smartcampus.smartcampus.security.revocation.InMemoryRevokedTokenStore;
import com.smartcampus.smartcampus.security.revocation.RedisRevokedTokenStore;
import com.smartcampus.smartcampus.security.revocation.RevokedTokenStoreConfig;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("RevokedTokenStore — Sprint 5 RM-AUTH-07 (mémoire / Redis)")
class RevokedTokenStoreTest {

    @Test
    @DisplayName("Mémoire : révoqué jusqu'à l'expiration, puis oublié")
    void memory() {
        InMemoryRevokedTokenStore store = new InMemoryRevokedTokenStore();
        store.revoke("h1", Instant.now().plusSeconds(60));
        store.revoke("h2", Instant.now().minusSeconds(1));
        assertThat(store.isRevoked("h1")).isTrue();
        assertThat(store.isRevoked("h2")).isFalse();
        assertThat(store.isRevoked("h3")).isFalse();
    }

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("Redis : clé préfixée avec un TTL égal à la durée de vie restante du token")
    void redis_setsKeyWithTtl() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(redis.hasKey("smartcampus:revoked-jwt:abc")).thenReturn(true);

        RedisRevokedTokenStore store = new RedisRevokedTokenStore(redis);
        store.revoke("abc", Instant.now().plusSeconds(600));

        verify(ops).set(eq("smartcampus:revoked-jwt:abc"), eq("1"),
                argThat((Duration d) -> d.getSeconds() > 590 && d.getSeconds() <= 600));
        // Révoqué par une autre instance : présent dans Redis seulement
        assertThat(new RedisRevokedTokenStore(redis).isRevoked("abc")).isTrue();
    }

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("Redis indisponible : la révocation reste connue de cette instance, sans erreur")
    void redis_down_fallsBackToMemory() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        doThrow(new RedisConnectionFailureException("down")).when(ops).set(anyString(), anyString(), any(Duration.class));
        when(redis.hasKey(anyString())).thenThrow(new RedisConnectionFailureException("down"));

        RedisRevokedTokenStore store = new RedisRevokedTokenStore(redis);
        assertThatCode(() -> store.revoke("abc", Instant.now().plusSeconds(60))).doesNotThrowAnyException();
        assertThat(store.isRevoked("abc")).isTrue();
        assertThat(store.isRevoked("other")).isFalse();
    }

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("Configuration : memory par défaut, redis sur demande, valeur inconnue refusée")
    void config() {
        RevokedTokenStoreConfig config = new RevokedTokenStoreConfig();
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mock(StringRedisTemplate.class));

        assertThat(config.revokedTokenStore("memory", provider).name()).isEqualTo("memory");
        assertThat(config.revokedTokenStore("REDIS", provider).name()).isEqualTo("redis");
        assertThatThrownBy(() -> config.revokedTokenStore("fichier", provider))
                .isInstanceOf(IllegalStateException.class);
    }
}
