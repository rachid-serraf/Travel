package com.travel.user.dto.request;

import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank @Size(min = 3, max = 100) String username,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull Role role,
        @NotNull Gender gender) {
    public CreateUserRequest(String username, String password, String name, String email, Role role) {
        this(username, password, name, email, role, Gender.FEMALE);
    }
}
