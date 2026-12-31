package com.travel.user.dto;

import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank @Size(min = 3, max = 100) String username,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Size(max = 201) String name,
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull Gender gender,
        @NotBlank @Size(max = 255) String address,
        @NotBlank @Size(max = 40) String phone) {
    /** Compatibility constructor; the supplied role is intentionally ignored. */
    public CreateUserRequest(String username, String password, String name, String email, Role ignoredRole) {
        this(username, password, name, name, name, email, Gender.FEMALE, "Not provided", "Not provided");
    }
}
