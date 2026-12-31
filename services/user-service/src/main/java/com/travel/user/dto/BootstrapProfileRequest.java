package com.travel.user.dto;

import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record BootstrapProfileRequest(
        @NotNull UUID id,
        @NotBlank String firstName,
        @NotBlank String lastName,
        @NotBlank String name,
        @NotBlank @Email String email,
        @NotNull Gender gender,
        @NotNull Role role,
        @NotBlank String address,
        @NotBlank String phone) {}
