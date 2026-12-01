package com.splitgraph.service;

import com.splitgraph.dto.v2.AuthDtos.AuthResponse;
import com.splitgraph.dto.v2.AuthDtos.ChangePasswordRequest;
import com.splitgraph.dto.v2.AuthDtos.LoginRequest;
import com.splitgraph.dto.v2.AuthDtos.RefreshRequest;
import com.splitgraph.dto.v2.AuthDtos.RegisterRequest;
import com.splitgraph.dto.v2.AuthDtos.UpdateProfileRequest;
import com.splitgraph.dto.v2.AuthDtos.UserProfileResponse;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.exception.ConflictException;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.exception.UnauthorizedException;
import com.splitgraph.model.PlatformRole;
import com.splitgraph.model.RefreshToken;
import com.splitgraph.model.User;
import com.splitgraph.repository.RefreshTokenRepository;
import com.splitgraph.repository.UserRepository;
import com.splitgraph.security.JwtService;
import com.splitgraph.security.TokenRevocationService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Handles registration, credential verification, JWT issuance, refresh-token rotation,
 * logout revocation, and profile updates.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenRevocationService tokenRevocationService;
    private final AuditLogService auditLogService;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       TokenRevocationService tokenRevocationService,
                       AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenRevocationService = tokenRevocationService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request, String ipAddress) {
        String normalizedEmail = request.email().trim().toLowerCase();
        String normalizedUpi = request.upiId().trim().toLowerCase();

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with email '" + normalizedEmail + "' already exists");
        }
        if (userRepository.existsByUpiIdIgnoreCase(normalizedUpi)) {
            throw new ConflictException("An account with UPI ID '" + normalizedUpi + "' already exists");
        }

        User user = new User(request.name().trim(), normalizedEmail, normalizedUpi);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setPlatformRole(PlatformRole.USER);
        user.setActive(true);
        user = userRepository.save(user);

        auditLogService.log(user.getId(), user.getEmail(), null,
                "USER_REGISTERED", "User", String.valueOf(user.getId()),
                "Registered new SplitGraph account", null, ipAddress);

        return issueTokens(user);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse login(LoginRequest request, String ipAddress) {
        String email = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!user.isActive() || user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            auditLogService.log(user.getId(), email, null,
                    "LOGIN_FAILED", "User", String.valueOf(user.getId()),
                    "Failed login attempt", null, ipAddress);
            throw new UnauthorizedException("Invalid email or password");
        }

        auditLogService.log(user.getId(), user.getEmail(), null,
                "USER_LOGIN", "User", String.valueOf(user.getId()),
                "Successful login", null, ipAddress);

        return issueTokens(user);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(RefreshRequest request, String ipAddress) {
        String rawToken = request.refreshToken().trim();
        String tokenHash = jwtService.hashToken(rawToken);

        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        User user = stored.getUser();
        if (stored.isRevoked()) {
            // Replay of a rotated/revoked refresh token signals theft -> revoke all active tokens for user
            refreshTokenRepository.revokeAllForUser(user.getId());
            auditLogService.log(user.getId(), user.getEmail(), null,
                    "REFRESH_TOKEN_REUSE_DETECTED", "RefreshToken", String.valueOf(stored.getId()),
                    "Revoked all sessions after refresh token replay attempt", null, ipAddress);
            throw new UnauthorizedException("Refresh token has been revoked");
        }

        if (stored.getExpiresAt().isBefore(Instant.now())) {
            stored.setRevoked(true);
            refreshTokenRepository.save(stored);
            throw new UnauthorizedException("Refresh token expired");
        }

        String nextRawToken = jwtService.generateOpaqueRefreshToken();
        String nextHash = jwtService.hashToken(nextRawToken);
        stored.setRevoked(true);
        stored.setReplacedByHash(nextHash);
        refreshTokenRepository.save(stored);

        RefreshToken rotated = new RefreshToken(
                user,
                nextHash,
                Instant.now().plusMillis(jwtService.getRefreshTokenExpirationMs())
        );
        refreshTokenRepository.save(rotated);

        String accessToken = jwtService.generateAccessToken(user);
        return new AuthResponse(
                accessToken,
                nextRawToken,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds(),
                toProfile(user)
        );
    }

    @Transactional
    public void logout(Long userId, String rawRefreshToken, String rawAccessToken, String ipAddress) {
        if (rawAccessToken != null && !rawAccessToken.isBlank()) {
            try {
                Claims claims = jwtService.parseAndValidate(rawAccessToken);
                if (claims.getExpiration() != null) {
                    tokenRevocationService.revokeAccessToken(claims.getId(), claims.getExpiration().toInstant());
                }
            } catch (JwtException ignored) {
                // Access token already expired/invalid
            }
        }
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenRepository.findByTokenHash(jwtService.hashToken(rawRefreshToken.trim()))
                    .ifPresent(token -> {
                        if (token.getUser().getId().equals(userId)) {
                            token.setRevoked(true);
                            refreshTokenRepository.save(token);
                        }
                    });
        } else {
            refreshTokenRepository.revokeAllForUser(userId);
        }

        userRepository.findById(userId).ifPresent(user ->
                auditLogService.log(user.getId(), user.getEmail(), null,
                        "USER_LOGOUT", "User", String.valueOf(user.getId()),
                        "User logged out and revoked tokens", null, ipAddress));
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toProfile(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request, String ipAddress) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        String newUpi = request.upiId().trim().toLowerCase();
        userRepository.findByUpiIdIgnoreCase(newUpi).ifPresent(other -> {
            if (!other.getId().equals(userId)) {
                throw new ConflictException("UPI ID '" + newUpi + "' is already used by another account");
            }
        });

        user.setName(request.name().trim());
        user.setUpiId(newUpi);
        user = userRepository.save(user);

        auditLogService.log(user.getId(), user.getEmail(), null,
                "PROFILE_UPDATED", "User", String.valueOf(user.getId()),
                "Updated profile name and UPI handle", null, ipAddress);

        return toProfile(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request, String ipAddress) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(userId);

        auditLogService.log(user.getId(), user.getEmail(), null,
                "PASSWORD_CHANGED", "User", String.valueOf(user.getId()),
                "Changed password and revoked existing refresh tokens", null, ipAddress);
    }

    private AuthResponse issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefresh = jwtService.generateOpaqueRefreshToken();
        RefreshToken refreshEntity = new RefreshToken(
                user,
                jwtService.hashToken(rawRefresh),
                Instant.now().plusMillis(jwtService.getRefreshTokenExpirationMs())
        );
        refreshTokenRepository.save(refreshEntity);

        return new AuthResponse(
                accessToken,
                rawRefresh,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds(),
                toProfile(user)
        );
    }

    public UserProfileResponse toProfile(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getUpiId(),
                user.getPlatformRole(),
                user.isActive(),
                user.getCreatedAt()
        );
    }
}
