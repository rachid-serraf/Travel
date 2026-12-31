package com.travel.auth.dto;

import com.travel.security.model.Gender;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;

public record UpdateCredentialRequest(@Email String email, @NotNull Gender gender) {}
