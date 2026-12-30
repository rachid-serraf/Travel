package com.travel.security

import com.travel.security.config.CommonSecurityAutoConfiguration
import com.travel.security.jwt.JwtAuthoritiesConverter
import org.springframework.security.access.hierarchicalroles.RoleHierarchy
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl
import org.springframework.security.oauth2.jwt.Jwt
import spock.lang.Specification

import java.time.Instant

class JwtAuthoritiesConverterSpec extends Specification {

    RoleHierarchy hierarchy =
            RoleHierarchyImpl.fromHierarchy(CommonSecurityAutoConfiguration.ROLE_HIERARCHY)
    JwtAuthoritiesConverter converter = new JwtAuthoritiesConverter(hierarchy, 'role')

    def 'admin inherits manager and traveler'() {
        expect:
        authoritiesFor('ADMIN') == ['ROLE_ADMIN', 'ROLE_MANAGER', 'ROLE_TRAVELER'] as Set
    }

    def 'manager inherits traveler only'() {
        expect:
        authoritiesFor('MANAGER') == ['ROLE_MANAGER', 'ROLE_TRAVELER'] as Set
    }

    def 'traveler has only traveler role'() {
        expect:
        authoritiesFor('TRAVELER') == ['ROLE_TRAVELER'] as Set
    }

    def 'missing role produces no authorities'() {
        given:
        def jwt = Jwt.withTokenValue('token')
                .header('alg', 'none')
                .subject('user')
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build()

        expect:
        converter.convert(jwt).isEmpty()
    }

    private Set<String> authoritiesFor(String role) {
        def jwt = Jwt.withTokenValue('token')
                .header('alg', 'none')
                .subject('user')
                .claim('role', role)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build()
        return converter.convert(jwt).collect { it.authority } as Set
    }
}
