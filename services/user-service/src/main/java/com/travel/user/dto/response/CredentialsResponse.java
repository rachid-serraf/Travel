package com.travel.user.dto.response;

import com.travel.security.model.Role;
import java.util.UUID;

public record CredentialsResponse(UUID id, String username, Role role, boolean enabled) {}
