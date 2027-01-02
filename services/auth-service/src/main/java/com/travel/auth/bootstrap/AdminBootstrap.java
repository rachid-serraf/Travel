package com.travel.auth.bootstrap;

import com.travel.auth.model.AuthUser;
import com.travel.auth.repository.AuthUserRepository;
import com.travel.security.model.Role;
import com.travel.security.model.Gender;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AuthUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String password;
    private final String email;

    public AdminBootstrap(AuthUserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${security.first-admin.username:admin}") String username,
            @Value("${security.first-admin.password:local-admin-password}") String password,
            @Value("${security.first-admin.email:}") String email) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.password = password;
        this.email = email;
    }

    @Override
    public void run(ApplicationArguments args) {
        String normalizedUsername = normalizeUsername(username);
        userRepository.findByUsername(normalizedUsername).ifPresent(existing -> {
            if (existing.getRole() == Role.ADMIN) {
                boolean changed = false;
                if (existing.getGender() != Gender.MALE) {
                    existing.setGender(Gender.MALE);
                    changed = true;
                }
                String configuredEmail = normalizeEmail(email);
                if (configuredEmail != null && !configuredEmail.equalsIgnoreCase(existing.getEmail())) {
                    existing.setEmail(configuredEmail);
                    changed = true;
                }
                if (changed) {
                    userRepository.save(existing);
                }
            }
        });
        if (password == null || password.isBlank()) {
            if (userRepository.findByUsername(normalizedUsername).isEmpty()) {
                log.warn("FIRST_ADMIN_PASSWORD is not configured; no initial admin account was created");
            }
            return;
        }
        if (userRepository.existsByUsername(normalizedUsername)) {
            return;
        }
        userRepository.save(new AuthUser(
                normalizedUsername,
                normalizeEmail(email),
                passwordEncoder.encode(password),
                Role.ADMIN,
                Gender.MALE,
                true));
        log.info("Created initial admin user '{}'", normalizedUsername);
    }

    private static String normalizeUsername(String username) {
        return username == null ? "" : username.trim();
    }

    private static String normalizeEmail(String email) {
        return email == null || email.isBlank() ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
