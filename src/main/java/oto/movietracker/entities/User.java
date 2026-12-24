package oto.movietracker.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import oto.movietracker.entities.enums.Role;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * An account. It is also the principal: Spring Security reads login name, role and status from it.
 * With {@code @DynamicUpdate} an update writes only the changed columns. Otherwise Hibernate writes them all,
 * and a role change could put back the old status of a user who was disabled in the same moment.
 */
@Entity
@DynamicUpdate
@Table(name = "users")
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    @Column(nullable = false, length = 60)
    private String passwordHash;

    @Column(nullable = false, unique = true, length = 30)
    private String displayName;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, length = 50)
    private String surname;

    @Column(nullable = false)
    private LocalDate birthDate;

    /** ISO code of two letters, e.g. IT. */
    @Column(length = 2)
    private String country;

    @Column(length = 500)
    private String bio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false, updatable = false)
    private Instant registeredAt = Instant.now();

    protected User() {
        // for JPA
    }

    public User(String email, String passwordHash, String displayName, String name, String surname,
                LocalDate birthDate, Role role) {
        setEmail(email);
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.name = name;
        this.surname = surname;
        this.birthDate = birthDate;
        this.role = role;
    }

    // UserDetails

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.name()));
    }

    /** The login name of this application is the email. */
    @Override
    public String getUsername() {
        return email;
    }

    /** Spring Security's name for the stored password, which here is the BCrypt hash. */
    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }

    // Getters and setters

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    /** Always lower case, so that the unique constraint also stops Ada@example.com after ada@example.com. */
    public void setEmail(String email) {
        this.email = email.toLowerCase(Locale.ROOT);
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSurname() {
        return surname;
    }

    public void setSurname(String surname) {
        this.surname = surname;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public void setBirthDate(LocalDate birthDate) {
        this.birthDate = birthDate;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }
}
