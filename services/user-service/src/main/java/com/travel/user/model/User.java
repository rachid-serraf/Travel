package com.travel.user.model;

import com.travel.security.model.Gender;
import com.travel.security.model.Role;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter
@Setter
public class User {
    @Id
    private UUID id;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @NotBlank
    @Column(nullable = false)
    private String name;

    @Email
    @NotBlank
    @Column(nullable = false, unique = true)
    private String email;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Gender gender;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(16) default 'TRAVELER'")
    private Role role = Role.TRAVELER;

    @Column(nullable = false)
    private String address;

    @Column(nullable = false)
    private String phone;

    protected User() {}

    public User(UUID id, String name, String email, Gender gender) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.gender = gender;
        this.role = Role.TRAVELER;
    }

    public User(UUID id, String name, String email) {
        this(id, name, name, name, email, Gender.FEMALE, "Not provided", "Not provided");
    }

    public User(UUID id, String firstName, String lastName, String name, String email,
            Gender gender, String address, String phone) {
        this(id, firstName, lastName, name, email, gender, Role.TRAVELER, address, phone);
    }

    public User(UUID id, String firstName, String lastName, String name, String email,
            Gender gender, Role role, String address, String phone) {
        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.name = name;
        this.email = email;
        this.gender = gender;
        this.role = role;
        this.address = address;
        this.phone = phone;
    }
}
