package com.travel.security

import com.travel.security.util.SecurityUtils
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import spock.lang.Specification

import java.time.Instant

class SecurityUtilsSpec extends Specification {

    UUID userId = UUID.randomUUID()
    UUID otherId = UUID.randomUUID()

    def cleanup() {
        SecurityContextHolder.clearContext()
    }

    def 'admin can access any resource'() {
        given:
        def jwt = jwt(userId, 'ADMIN')

        expect:
        SecurityUtils.isAdmin(jwt)
        SecurityUtils.isOwnerOrAdmin(jwt, otherId)
    }

    def 'non-admin can access own resource only'() {
        given:
        def jwt = jwt(userId, 'TRAVELER')

        expect:
        SecurityUtils.isOwnerOrAdmin(jwt, userId)
        !SecurityUtils.isOwnerOrAdmin(jwt, otherId)

        when:
        SecurityUtils.requireOwnerOrAdmin(jwt, otherId)

        then:
        thrown(AccessDeniedException)
    }

    def 'reads current user id from security context'() {
        given:
        def jwt = jwt(userId, 'ADMIN')
        SecurityContextHolder.context.authentication = new JwtAuthenticationToken(
                jwt, [new SimpleGrantedAuthority('ROLE_ADMIN')])

        expect:
        SecurityUtils.requireCurrentUserId() == userId
        SecurityUtils.isAdmin()
        SecurityUtils.isOwnerOrAdmin(otherId)
    }

    def 'non-jwt authentication has no current user id'() {
        given:
        SecurityContextHolder.context.authentication =
                new UsernamePasswordAuthenticationToken('user', 'n/a', [])

        expect:
        SecurityUtils.currentUserId().isEmpty()
    }

    private Jwt jwt(UUID id, String role) {
        return Jwt.withTokenValue('token')
                .header('alg', 'none')
                .subject(id.toString())
                .claim('role', role)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build()
    }
}
