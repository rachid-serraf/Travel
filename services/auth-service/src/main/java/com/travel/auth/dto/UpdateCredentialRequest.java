package com.travel.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.travel.security.model.Role;

public record UpdateCredentialRequest(
        @Email @Size(max = 255) String email,
        @NotNull Role role) {}
