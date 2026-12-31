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
        @NotNull Role role,
        @NotNull Gender gender,
        @NotBlank @Size(max = 255) String address,
        @NotBlank @Size(max = 40) String phone) {
    public CreateUserRequest(String username, String password, String firstName, String lastName,
            String name, String email, Gender gender, String address, String phone) {
        this(username, password, firstName, lastName, name, email, Role.TRAVELER, gender, address, phone);
    }

    public CreateUserRequest(String username, String password, String name, String email, Role role) {
        this(username, password, name, name, name, email, role, Gender.FEMALE, "Not provided", "Not provided");
    }
}
