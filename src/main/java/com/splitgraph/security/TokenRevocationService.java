package com.splitgraph.security;

import com.splitgraph.config.SplitGraphProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks revoked JWT access token IDs (jti) on logout or password change until token expiry.
 */
@Service
public class TokenRevocationService {

    private static final int MAX_LOCAL_ENTRIES = 20_000;

    private final SplitGraphProperties properties;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ConcurrentHashMap<String, Instant> revokedJtis = new ConcurrentHashMap<>();

    public TokenRevocationService(SplitGraphProperties properties,
                                  ObjectProvider<StringRedisTemplate> redisProvider) {
        this.properties = properties;
        this.redisProvider = redisProvider;
    }

    public void revokeAccessToken(String jti, Instant expiresAt) {
        if (jti == null || jti.isBlank() || expiresAt == null) {
            return;
        }
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }

        if (properties.getRedis().isEnabled()) {
            StringRedisTemplate redis = redisProvider.getIfAvailable();
            if (redis != null) {
                try {
                    redis.opsForValue().set("sg:jwt:revoked:" + jti, "1", ttl);
                    return;
                } catch (Exception ignored) {
                    // fall back to local memory store
                }
            }
        }

        if (revokedJtis.size() > MAX_LOCAL_ENTRIES) {
            Instant now = Instant.now();
            for (Map.Entry<String, Instant> entry : revokedJtis.entrySet()) {
                if (entry.getValue().isBefore(now)) {
                    revokedJtis.remove(entry.getKey());
                }
            }
        }
        revokedJtis.put(jti, expiresAt);
    }

    public boolean isRevoked(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        if (properties.getRedis().isEnabled()) {
            StringRedisTemplate redis = redisProvider.getIfAvailable();
            if (redis != null) {
                try {
                    Boolean exists = redis.hasKey("sg:jwt:revoked:" + jti);
                    if (Boolean.TRUE.equals(exists)) {
                        return true;
                    }
                } catch (Exception ignored) {
                    // fall through to local map
                }
            }
        }

        Instant exp = revokedJtis.get(jti);
        if (exp == null) {
            return false;
        }
        if (exp.isBefore(Instant.now())) {
            revokedJtis.remove(jti);
            return false;
        }
        return true;
    }
}
