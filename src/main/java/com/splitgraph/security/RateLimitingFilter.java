package com.splitgraph.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitgraph.config.SplitGraphProperties;
import com.splitgraph.dto.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Sliding-window rate limiter protecting authentication and AI endpoints.
 * Uses Redis INCR/EXPIRE when enabled and falls back cleanly to a bounded in-memory window.
 */
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final int MAX_LOCAL_KEYS = 10_000;
    private static final long WINDOW_MS = 60_000L;

    private record WindowCounter(long windowStartMs, AtomicInteger count) {
    }

    private final ConcurrentHashMap<String, WindowCounter> localBuckets = new ConcurrentHashMap<>();
    private final SplitGraphProperties properties;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper objectMapper;

    public RateLimitingFilter(SplitGraphProperties properties,
                              ObjectProvider<StringRedisTemplate> redisProvider,
                              ObjectMapper objectMapper) {
        this.properties = properties;
        this.redisProvider = redisProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        int limit = resolveLimitForPath(path);
        if (limit <= 0) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = resolveClientIp(request) + ":" + bucketName(path);
        if (!allowRequest(clientKey, limit)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            ApiErrorResponse error = new ApiErrorResponse(
                    Instant.now(),
                    HttpStatus.TOO_MANY_REQUESTS.value(),
                    HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
                    "RATE_LIMIT_EXCEEDED",
                    "Too many requests. Please wait a minute before retrying.",
                    List.of(),
                    path
            );
            response.getWriter().write(objectMapper.writeValueAsString(error));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private int resolveLimitForPath(String path) {
        if (path.startsWith("/api/v2/auth/login") || path.startsWith("/api/v2/auth/register")) {
            return 60;
        }
        if (path.startsWith("/api/v2/ai/")) {
            return 40;
        }
        return 0;
    }

    private String bucketName(String path) {
        if (path.startsWith("/api/v2/auth/")) {
            return "auth";
        }
        return "ai";
    }

    private boolean allowRequest(String key, int limit) {
        if (properties.getRedis().isEnabled()) {
            StringRedisTemplate redis = redisProvider.getIfAvailable();
            if (redis != null) {
                try {
                    String redisKey = "sg:rl:" + key;
                    Long current = redis.opsForValue().increment(redisKey);
                    if (current != null && current == 1L) {
                        redis.expire(redisKey, Duration.ofMillis(WINDOW_MS));
                    }
                    return current == null || current <= limit;
                } catch (Exception ignored) {
                    // Graceful fallback to local limiter if Redis is temporarily unreachable
                }
            }
        }

        if (localBuckets.size() > MAX_LOCAL_KEYS) {
            localBuckets.clear();
        }
        long now = System.currentTimeMillis();
        WindowCounter counter = localBuckets.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStartMs() >= WINDOW_MS) {
                return new WindowCounter(now, new AtomicInteger(1));
            }
            existing.count().incrementAndGet();
            return existing;
        });
        return counter.count().get() <= limit;
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
