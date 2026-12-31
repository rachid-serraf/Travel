package com.travel.user.dto;

import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Size(max = 201) String name,
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull Role role,
        @NotNull Gender gender,
        @NotBlank @Size(max = 255) String address,
        @NotBlank @Size(max = 40) String phone) {}
