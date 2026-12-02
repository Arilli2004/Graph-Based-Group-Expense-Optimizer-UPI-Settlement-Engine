package com.splitgraph.security;

import com.splitgraph.config.SplitGraphProperties;
import io.jsonwebtoken.io.Decoders;
import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Fails fast on startup when running with the {@code prod} Spring profile if default
 * development secrets or unsafe wildcard CORS settings are still configured.
 */
@Component
public class ProductionSecurityValidator {

    private static final String DEV_JWT_SECRET =
            "c3BsaXRncmFwaC12Mi1kZXYtc2VjcmV0LWtleS1mb3ItbG9jYWwtdGVzdGluZy1vbmx5LTI1NmJpdA==";
    private static final String DEV_AI_TOKEN = "splitgraph-internal-dev-token";

    private final Environment environment;
    private final SplitGraphProperties properties;

    public ProductionSecurityValidator(Environment environment, SplitGraphProperties properties) {
        this.environment = environment;
        this.properties = properties;
    }

    @PostConstruct
    public void validateProductionSecrets() {
        if (!environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        String jwtSecret = properties.getSecurity().getJwtSecret();
        if (jwtSecret == null || jwtSecret.isBlank() || DEV_JWT_SECRET.equals(jwtSecret)) {
            throw new IllegalStateException("Production profile requires a non-default JWT_SECRET.");
        }
        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(jwtSecret);
        } catch (IllegalArgumentException ex) {
            keyBytes = jwtSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
        if (keyBytes.length < 32) {
            throw new IllegalStateException("Production JWT_SECRET must be at least 256 bits (32 bytes).");
        }

        String aiToken = properties.getAi().getInternalToken();
        if (aiToken == null || aiToken.isBlank() || DEV_AI_TOKEN.equals(aiToken) || aiToken.length() < 24) {
            throw new IllegalStateException("Production profile requires a strong non-default AI_INTERNAL_TOKEN (>=24 chars).");
        }

        List<String> origins = properties.getSecurity().getAllowedOrigins();
        if (origins == null || origins.isEmpty() || origins.contains("*")) {
            throw new IllegalStateException("Production CORS_ALLOWED_ORIGINS must explicitly list trusted HTTPS origins without '*'.");
        }
    }
}
