package com.lab.school.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lab.school.entity.enums.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Пользователь системы. Пароль хранится только как BCrypt-хеш и никогда не попадает в DTO:
 * у поля нет геттера в ответах API, а сущность наружу не сериализуется (Entity != DTO).
 */
@Entity
@Table(name = "users")
@Getter
@Setter
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(min = 3, max = 50)
    @Pattern(regexp = "^[a-zA-Z0-9._-]+$")
    @Column(name = "username", nullable = false, unique = true, length = 50)
    private String username;

    @NotBlank
    @Size(max = 150)
    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @NotBlank
    @Email
    @Size(max = 150)
    @Column(name = "email", nullable = false, unique = true, length = 150)
    private String email;

    @Size(max = 20)
    @Pattern(regexp = "^\\+?[0-9 ()-]{7,20}$", message = "некорректный номер телефона")
    @Column(name = "phone", length = 20)
    private String phone;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    private UserRole role;

    /**
     * BCrypt-хеш пароля. {@code @JsonIgnore} — защита на случай, если сущность когда-нибудь
     * попадёт в сериализацию напрямую.
     */
    @JsonIgnore
    @Size(max = 100)
    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Setter(AccessLevel.NONE)
    @NotNull
    @PastOrPresent
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * Many-to-Many: users &lt;-&gt; roles (таблица user_roles).
     */
    @Setter(AccessLevel.NONE)
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public boolean hasRole(UserRole roleName) {
        return roles.stream().anyMatch(r -> r.getName() == roleName);
    }

    /**
     * Все роли пользователя: основная + дополнительные (M:N users <-> roles).
     */
    public Set<UserRole> allRoles() {
        Set<UserRole> all = new java.util.TreeSet<>();
        all.add(role);
        roles.forEach(r -> all.add(r.getName()));
        return all;
    }
}
