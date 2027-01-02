package com.travel.auth.service;

import com.travel.auth.model.AuthUser;
import com.travel.auth.security.JwtKeyProvider;
import com.travel.security.config.SecurityProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final JwtKeyProvider keyProvider;
    private final SecurityProperties securityProperties;
    private final Clock clock;

    public JwtService(JwtEncoder jwtEncoder, JwtKeyProvider keyProvider,
            SecurityProperties securityProperties, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.keyProvider = keyProvider;
        this.securityProperties = securityProperties;
        this.clock = clock;
    }

    public String createAccessToken(AuthUser user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(securityProperties.getJwt().getAccessTokenTtl());
        JwtClaimsSet.Builder claimsBuilder = JwtClaimsSet.builder()
                .issuer(securityProperties.getJwt().getIssuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(java.util.UUID.randomUUID().toString())
                .claim("role", user.getRole().name())
                .claim("gender", user.getGender().name())
                .claim("username", user.getUsername());
        if (user.getEmail() != null) {
            claimsBuilder.claim("email", user.getEmail());
        }
        JwtClaimsSet claims = claimsBuilder.build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256)
                .keyId(keyProvider.getKeyId())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long accessTokenTtlSeconds() {
        return securityProperties.getJwt().getAccessTokenTtl().toSeconds();
    }

    public Map<String, Object> jwks() {
        return keyProvider.getPublicJwkSet().toJSONObject();
    }
}
