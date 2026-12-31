package com.travel.auth.model;

import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "auth_users")
public class AuthUser {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(unique = true, length = 255)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(16) default 'FEMALE'")
    private Gender gender;

    @Column(nullable = false)
    private boolean enabled = true;

    protected AuthUser() {}

    public AuthUser(String username, String passwordHash, Role role, boolean enabled) {
        this(username, null, passwordHash, role, defaultGender(role), enabled);
    }

    public AuthUser(String username, String email, String passwordHash, Role role, boolean enabled) {
        this(username, email, passwordHash, role, defaultGender(role), enabled);
    }

    public AuthUser(String username, String email, String passwordHash, Role role, Gender gender, boolean enabled) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.gender = gender;
        this.enabled = enabled;
    }

    public AuthUser(UUID id, String username, String email, String passwordHash, Role role, Gender gender,
            boolean enabled) {
        this(username, email, passwordHash, role, gender, enabled);
        this.id = id;
    }

    public UUID getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public Gender getGender() { return gender; }
    public boolean isEnabled() { return enabled; }

    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setEmail(String email) { this.email = email; }
    public void setRole(Role role) { this.role = role; }
    public void setGender(Gender gender) { this.gender = gender; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    private static Gender defaultGender(Role role) {
        return role == Role.ADMIN ? Gender.MALE : Gender.FEMALE;
    }
}
