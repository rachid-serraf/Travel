package com.travel.security.util;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public final class SecurityUtils {

    private SecurityUtils() {}

    public static Optional<UUID> currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            return parseUuid(jwtAuth.getToken().getSubject());
        }
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            return parseUuid(jwt.getSubject());
        }
        return Optional.empty();
    }

    public static UUID requireCurrentUserId() {
        return currentUserId().orElseThrow(() ->
                new AccessDeniedException("Authenticated user is required"));
    }

    public static boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    public static boolean isOwnerOrAdmin(UUID ownerId) {
        if (isAdmin()) {
            return true;
        }
        return ownerId != null && currentUserId().map(ownerId::equals).orElse(false);
    }

    public static void requireOwnerOrAdmin(UUID ownerId) {
        if (!isOwnerOrAdmin(ownerId)) {
            throw new AccessDeniedException("Only the owner or an administrator may access this resource");
        }
    }

    public static UUID userId(Jwt jwt) {
        return parseUuid(jwt.getSubject()).orElseThrow(() ->
                new AccessDeniedException("JWT subject is not a valid user id"));
    }

    public static boolean isAdmin(Jwt jwt) {
        Object role = jwt.getClaim("role");
        if (role instanceof String value) {
            return "ADMIN".equalsIgnoreCase(value.trim());
        }
        if (role instanceof java.util.Collection<?> roles) {
            return roles.stream().anyMatch(r -> r != null && "ADMIN".equalsIgnoreCase(r.toString().trim()));
        }
        return false;
    }

    public static boolean isOwnerOrAdmin(Jwt jwt, UUID ownerId) {
        return isAdmin(jwt) || (ownerId != null && ownerId.equals(userId(jwt)));
    }

    public static void requireOwnerOrAdmin(Jwt jwt, UUID ownerId) {
        if (!isOwnerOrAdmin(jwt, ownerId)) {
            throw new AccessDeniedException("Only the owner or an administrator may access this resource");
        }
    }

    private static Optional<UUID> parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
