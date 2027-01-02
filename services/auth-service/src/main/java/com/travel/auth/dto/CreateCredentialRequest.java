package com.travel.auth.dto;

import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateCredentialRequest(
        @NotBlank @Size(min = 3, max = 100) String username,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotNull Role role,
        @Email @Size(max = 255) String email,
        @NotNull Gender gender) {}
