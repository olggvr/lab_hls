package com.lab.school.service;

import com.lab.school.entity.User;
import com.lab.school.entity.enums.UserRole;
import com.lab.school.integration.CredentialsVerifyRequest;
import com.lab.school.integration.CredentialsVerifyResponse;
import com.lab.school.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Проверка логина и пароля для auth-service. Хеш BCrypt не покидает user-service.
 * Для несуществующего логина всё равно выполняется BCrypt-сравнение с фиктивным хешем —
 * время ответа не выдаёт, существует ли пользователь (защита от перебора логинов).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CredentialsService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private volatile String dummyHash;

    public CredentialsVerifyResponse verify(CredentialsVerifyRequest request) {
        Optional<User> user = userRepository.findByUsername(request.username());
        String hash = user.map(User::getPasswordHash).orElse(null);
        if (hash == null) {
            passwordEncoder.matches(request.password(), dummyHash());
            return CredentialsVerifyResponse.invalid();
        }
        if (!passwordEncoder.matches(request.password(), hash)) {
            return CredentialsVerifyResponse.invalid();
        }
        User found = user.get();
        return new CredentialsVerifyResponse(true, found.getId(), found.getUsername(),
                found.allRoles().stream().map(UserRole::name).toList());
    }

    private String dummyHash() {
        if (dummyHash == null) {
            dummyHash = passwordEncoder.encode("dummy-password-for-timing");
        }
        return dummyHash;
    }
}
