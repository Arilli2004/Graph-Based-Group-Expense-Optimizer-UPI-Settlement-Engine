package com.splitgraph.dto.v2;

import com.splitgraph.model.PlatformRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 100, message = "Name must be at most 100 characters")
            String name,

            @NotBlank(message = "Email is required")
            @Email(message = "Valid email is required")
            @Size(max = 150)
            String email,

            @NotBlank(message = "UPI ID is required")
            @Pattern(
                    regexp = "^[a-zA-Z0-9.\\-_]{2,}@[a-zA-Z0-9]{2,}$",
                    message = "UPI ID must look like username@bankhandle"
            )
            String upiId,

            @NotBlank(message = "Password is required")
            @Size(min = 8, max = 100, message = "Password must be 8-100 characters")
            String password
    ) {
    }

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Valid email is required")
            String email,

            @NotBlank(message = "Password is required")
            String password
    ) {
    }

    public record RefreshRequest(
            @NotBlank(message = "Refresh token is required")
            String refreshToken
    ) {
    }

    public record LogoutRequest(
            String refreshToken
    ) {
    }

    public record UpdateProfileRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 100)
            String name,

            @NotBlank(message = "UPI ID is required")
            @Pattern(regexp = "^[a-zA-Z0-9.\\-_]{2,}@[a-zA-Z0-9]{2,}$", message = "Invalid UPI ID format")
            String upiId
    ) {
    }

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {
    }

    public record UserProfileResponse(
            Long id,
            String name,
            String email,
            String upiId,
            PlatformRole platformRole,
            boolean active,
            Instant createdAt
    ) {
    }

    public record AuthResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresInSeconds,
            UserProfileResponse user
    ) {
    }
}
