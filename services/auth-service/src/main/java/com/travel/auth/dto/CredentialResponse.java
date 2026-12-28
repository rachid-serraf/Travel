package com.travel.auth.dto;

import com.travel.security.model.Role;
import java.util.UUID;

public record CredentialResponse(UUID id, String username, Role role, boolean enabled) {}
