package com.travel.security.jwt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

public class JwtAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private final RoleHierarchy roleHierarchy;
    private final String roleClaim;

    public JwtAuthoritiesConverter(RoleHierarchy roleHierarchy, String roleClaim) {
        this.roleHierarchy = roleHierarchy;
        this.roleClaim = roleClaim;
    }

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Object rawRole = jwt.getClaim(roleClaim);
        List<GrantedAuthority> authorities = new ArrayList<>();
        if (rawRole instanceof Collection<?> roles) {
            roles.forEach(role -> addRole(authorities, role));
        } else if (rawRole instanceof String role) {
            for (String part : role.split(",")) {
                addRole(authorities, part);
            }
        }
        List<GrantedAuthority> expanded =
                new ArrayList<>(roleHierarchy.getReachableGrantedAuthorities(authorities));
        return expanded;
    }

    private void addRole(List<GrantedAuthority> authorities, Object role) {
        if (role == null) {
            return;
        }
        String value = role.toString().trim().toUpperCase(Locale.ROOT);
        if (value.isEmpty()) {
            return;
        }
        if (!value.startsWith("ROLE_")) {
            value = "ROLE_" + value;
        }
        authorities.add(new SimpleGrantedAuthority(value));
    }
}
