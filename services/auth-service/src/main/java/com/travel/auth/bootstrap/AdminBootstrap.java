package com.travel.auth.bootstrap;

import com.travel.auth.model.AuthUser;
import com.travel.auth.repository.AuthUserRepository;
import com.travel.auth.service.JwtService;
import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AdminBootstrap implements CommandLineRunner {
    private final AuthUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String password;
    private final String email;
    private final JwtService jwtService;
    private final RestClient userClient;

    public AdminBootstrap(AuthUserRepository userRepository, PasswordEncoder passwordEncoder,
            @Value("${security.first-admin.username:admin}") String username,
            @Value("${security.first-admin.password:}") String password,
            @Value("${security.first-admin.email:}") String email) {
        this(userRepository, passwordEncoder, username, password, email, null, null);
    }

    @Autowired
    public AdminBootstrap(AuthUserRepository userRepository, PasswordEncoder passwordEncoder,
            JwtService jwtService, RestClient.Builder builder,
            @Value("${security.first-admin.username:admin}") String username,
            @Value("${security.first-admin.password:}") String password,
            @Value("${security.first-admin.email:}") String email,
            @Value("${services.user.url:http://localhost:8082}") String userServiceUrl) {
        this(userRepository, passwordEncoder, username, password, email, jwtService,
                builder.baseUrl(userServiceUrl).build());
    }

    private AdminBootstrap(AuthUserRepository userRepository, PasswordEncoder passwordEncoder,
            String username, String password, String email, JwtService jwtService, RestClient userClient) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.password = password;
        this.email = email;
        this.jwtService = jwtService;
        this.userClient = userClient;
    }

    @Override
    public void run(String... args) {
        String cleanUsername = username == null ? "" : username.trim();
        if (cleanUsername.isEmpty()) return;
        boolean exists = userRepository.existsByUsername(cleanUsername);
        AuthUser admin = exists && userClient != null
                ? userRepository.findByUsername(cleanUsername).orElse(null) : null;
        if (!exists) {
            if (password == null || password.isBlank() || email == null || email.isBlank()) return;
            admin = new AuthUser(cleanUsername, email.trim().toLowerCase(Locale.ROOT),
                    passwordEncoder.encode(password), Role.ADMIN);
            userRepository.save(admin);
        }
        if (userClient == null || jwtService == null || admin == null || admin.getEmail() == null) return;
        String[] parts = cleanUsername.split("[._-]", 2);
        String firstName = parts[0];
        String lastName = parts.length > 1 ? parts[1] : "Administrator";
        for (int attempt = 1; attempt <= 6; attempt++) {
            try {
                userClient.post().uri("/api/users/bootstrap").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + jwtService.createAccessToken(admin))
                        .body(new BootstrapProfile(admin.getId(), firstName, lastName,
                                firstName + " " + lastName, admin.getEmail(), Gender.MALE, Role.ADMIN))
                        .retrieve().toBodilessEntity();
                return;
            } catch (org.springframework.web.client.ResourceAccessException ex) {
                if (attempt == 6) {
                    org.slf4j.LoggerFactory.getLogger(AdminBootstrap.class)
                            .warn("Could not reach User Service to create the initial admin profile", ex);
                    return;
                }
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            } catch (org.springframework.web.client.RestClientException ex) {
                org.slf4j.LoggerFactory.getLogger(AdminBootstrap.class)
                        .warn("Could not create the initial admin profile in User Service", ex);
                return;
            }
        }
    }

    private record BootstrapProfile(java.util.UUID id, String firstName, String lastName,
            String name, String email, Gender gender, Role role, String address, String phone) {
        BootstrapProfile(java.util.UUID id, String firstName, String lastName, String name,
                String email, Gender gender, Role role) {
            this(id, firstName, lastName, name, email, gender, role, "Administrative office", "Not provided");
        }
    }
}
