package com.travel.user.dto;

import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import java.util.UUID;

public record UserResponse(UUID id, String firstName, String lastName, String name,
        String email, Gender gender, String address, String phone, Role role) {}
