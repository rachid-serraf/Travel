package com.travel.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record UpdateCredentialRequest(@Email @Size(max = 255) String email) {}
