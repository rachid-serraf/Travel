package com.travel.auth.service;

import com.travel.auth.dto.CreateCredentialRequest;
import com.travel.auth.dto.CredentialResponse;
import com.travel.auth.dto.LoginRequest;
import com.travel.auth.dto.RefreshRequest;
import com.travel.auth.dto.TokenResponse;
import com.travel.auth.dto.UpdateCredentialRequest;
import com.travel.auth.exception.AccountDisabledException;
import com.travel.auth.exception.AuthUserNotFoundException;
import com.travel.auth.exception.BadCredentialsException;
import com.travel.auth.exception.DuplicateUsernameException;
import com.travel.auth.exception.DuplicateEmailException;
import com.travel.auth.exception.InvalidRefreshTokenException;
import com.travel.auth.model.AuthUser;
import com.travel.auth.model.RefreshToken;
import com.travel.auth.repository.AuthUserRepository;
import com.travel.auth.repository.RefreshTokenRepository;
import com.travel.security.config.SecurityProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.List;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AuthUserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SecurityProperties securityProperties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(AuthUserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            SecurityProperties securityProperties,
            Clock clock) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.securityProperties = securityProperties;
        this.clock = clock;
    }

    @Transactional
    public TokenResponse login(LoginRequest request) {
        String identifier = request.username().trim();

        AuthUser user = userRepository.findByUsernameIgnoreCaseOrEmailIgnoreCase(identifier, identifier)
                .orElseThrow(BadCredentialsException::new);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException();
        }
        if (!user.isEnabled()) {
            throw new AccountDisabledException();
        }
        return issueTokens(user);
    }

    @Transactional
    public TokenResponse refresh(RefreshRequest request) {
        String tokenHash = hashToken(request.refreshToken());
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(InvalidRefreshTokenException::new);
        Instant now = clock.instant();
        if (stored.isRevoked() || !stored.getExpiresAt().isAfter(now)) {
            throw new InvalidRefreshTokenException();
        }
        AuthUser user = userRepository.findById(stored.getUserId())
                .orElseThrow(InvalidRefreshTokenException::new);
        if (!user.isEnabled()) {
            throw new AccountDisabledException();
        }
        stored.revoke();
        refreshTokenRepository.save(stored);
        return issueTokens(user);
    }

    @Transactional
    public void logout(RefreshRequest request) {
        refreshTokenRepository.findByTokenHash(hashToken(request.refreshToken()))
                .ifPresent(token -> {
                    token.revoke();
                    refreshTokenRepository.save(token);
                });
    }

    @Transactional
    public CredentialResponse createCredentials(CreateCredentialRequest request) {
        String username = request.username().trim();
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new DuplicateUsernameException(username);
        }
        String email = request.email() == null ? null : request.email().trim().toLowerCase(Locale.ROOT);
        if (email != null && userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateEmailException(email);
        }
        AuthUser saved = userRepository.save(new AuthUser(
                username,
                email,
                passwordEncoder.encode(request.password()),
                request.role(),
                request.gender(),
                true));
        return toCredentialResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CredentialResponse> findAllCredentials() {
        return userRepository.findAll().stream().map(AuthService::toCredentialResponse).toList();
    }

    @Transactional
    public void disableCredentials(UUID id) {
        AuthUser user = userRepository.findById(id)
                .orElseThrow(() -> new AuthUserNotFoundException(id));
        user.setEnabled(false);
        userRepository.save(user);
        refreshTokenRepository.revokeAllByUserId(id);
    }

    @Transactional
    public void updateCredentials(UUID id, UpdateCredentialRequest request) {
        AuthUser user = userRepository.findById(id)
                .orElseThrow(() -> new AuthUserNotFoundException(id));
        user.setEmail(request.email() == null ? null : request.email().trim().toLowerCase(Locale.ROOT));
        user.setGender(request.gender());
        userRepository.save(user);
    }

    @Transactional
    public void deleteCredentials(UUID id) {
        if (!userRepository.existsById(id)) {
            throw new AuthUserNotFoundException(id);
        }
        refreshTokenRepository.deleteAllByUserId(id);
        userRepository.deleteById(id);
    }

    private TokenResponse issueTokens(AuthUser user) {
        String accessToken = jwtService.createAccessToken(user);
        String refreshToken = createRefreshToken(user.getId());
        return new TokenResponse(
                accessToken,
                refreshToken,
                "Bearer",
                jwtService.accessTokenTtlSeconds(),
                user.getId(),
                user.getUsername(),
                user.getRole(),
                user.getGender(),
                user.getEmail());
    }

    private String createRefreshToken(UUID userId) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        Instant expiresAt = now.plus(securityProperties.getJwt().getRefreshTokenTtl());
        refreshTokenRepository.save(new RefreshToken(hashToken(rawToken), userId, expiresAt, now));
        return rawToken;
    }

    private static String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    private static CredentialResponse toCredentialResponse(AuthUser user) {
        return new CredentialResponse(
                user.getId(), user.getUsername(), user.getRole(), user.isEnabled());
    }
}
