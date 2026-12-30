package com.travel.auth.bootstrap;

import com.travel.auth.model.AuthUser;
import com.travel.auth.repository.AuthUserRepository;
import com.travel.security.model.Role;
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

    public AdminBootstrap(AuthUserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${security.first-admin.username:admin}") String username,
            @Value("${security.first-admin.password:local-admin-password}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (password == null || password.isBlank()) {
            if (userRepository.findByUsername(username).isEmpty()) {
                log.warn("FIRST_ADMIN_PASSWORD is not configured; no initial admin account was created");
            }
            return;
        }
        if (userRepository.existsByUsername(username)) {
            return;
        }
        userRepository.save(new AuthUser(
                username.trim(),
                passwordEncoder.encode(password),
                Role.ADMIN,
                true));
        log.info("Created initial admin user '{}'", username);
    }
}
