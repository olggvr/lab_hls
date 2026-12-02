package com.lab.school.service;

import com.lab.school.dto.user.PasswordChangeRequest;
import com.lab.school.dto.user.PasswordPolicy;
import com.lab.school.dto.user.UserCreateRequest;
import com.lab.school.event.UserChangedDomainEvent;
import com.lab.school.exception.BusinessException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.lab.school.dto.user.UserResponse;
import com.lab.school.entity.Role;
import com.lab.school.entity.User;
import com.lab.school.entity.enums.UserRole;
import com.lab.school.exception.ConflictException;
import com.lab.school.exception.NotFoundException;
import com.lab.school.mapper.UserMapper;
import com.lab.school.repository.RoleRepository;
import com.lab.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private ApplicationEventPublisher events;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, roleRepository, Mappers.getMapper(UserMapper.class),
                passwordEncoder, events);
    }

    @Test
    void createUser_assignsMainRole_andNeverExposesCredentials() {
        UserCreateRequest request = new UserCreateRequest(
                "teacher1", "Учитель", "t@school.local", null, UserRole.TEACHER, "Secret123");
        when(userRepository.existsByUsername("teacher1")).thenReturn(false);
        when(userRepository.existsByEmail("t@school.local")).thenReturn(false);
        when(roleRepository.findByName(UserRole.TEACHER)).thenReturn(Optional.of(new Role(UserRole.TEACHER)));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse response = userService.createUser(request);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getUsername()).isEqualTo("teacher1");
        assertThat(saved.getRole()).isEqualTo(UserRole.TEACHER);
        assertThat(response.roles()).containsExactly(UserRole.TEACHER);
        assertThat(response.username()).isEqualTo("teacher1");
        // пароль хранится только как BCrypt-хеш и не равен исходному
        assertThat(saved.getPasswordHash()).startsWith("$2a$").isNotEqualTo("Secret123");
        assertThat(passwordEncoder.matches("Secret123", saved.getPasswordHash())).isTrue();
        // в DTO ответа нет ни пароля, ни хеша
        assertThat(UserResponse.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("password", "passwordHash");
        // об изменении узнают другие сервисы (после коммита -> Kafka)
        verify(events).publishEvent(any(UserChangedDomainEvent.class));
    }

    @Test
    void changePassword_requiresCurrentPassword() {
        User user = new User();
        user.setPasswordHash(passwordEncoder.encode("OldPass123"));
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.changePassword(5L, new PasswordChangeRequest("wrong", "NewPass123")))
                .isInstanceOf(BusinessException.class);

        userService.changePassword(5L, new PasswordChangeRequest("OldPass123", "NewPass123"));
        assertThat(passwordEncoder.matches("NewPass123", user.getPasswordHash())).isTrue();
    }

    @Test
    void passwordPolicy_rejectsMultibytePasswordThatCouldExceedBcryptLimit() {
        String multibyte = "Password1" + "я".repeat(32);

        assertThat(multibyte).hasSize(41);
        assertThat(multibyte.getBytes(java.nio.charset.StandardCharsets.UTF_8)).hasSize(73);
        assertThat(multibyte).doesNotMatch(PasswordPolicy.REGEX);
    }

    @Test
    void createUser_withTakenUsername_throwsConflict() {
        when(userRepository.existsByUsername("dup")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser(new UserCreateRequest(
                "dup", "X", "x@school.local", null, UserRole.STUDENT, "Secret123")))
                .isInstanceOf(ConflictException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void requireUser_withUnknownId_throwsNotFound() {
        when(userRepository.findById(777L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.requireUser(777L))
                .isInstanceOf(NotFoundException.class);
    }
}
