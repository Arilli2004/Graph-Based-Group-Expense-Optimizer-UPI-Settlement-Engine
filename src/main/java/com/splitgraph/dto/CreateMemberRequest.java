package com.splitgraph.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateMemberRequest(
        @NotBlank(message = "Member name is required")
        @Size(max = 100, message = "Name must be at most 100 characters")
        String name,

        @Email(message = "Email must be valid")
        @Size(max = 150, message = "Email must be at most 150 characters")
        String email,

        @NotBlank(message = "UPI ID is required")
        @Pattern(
                regexp = "^[a-zA-Z0-9.\\-_]{2,}@[a-zA-Z0-9]{2,}$",
                message = "UPI ID must look like username@bankhandle (e.g. rahul@okaxis)"
        )
        String upiId
) {
}
