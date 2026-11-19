package com.lab.school.security;

import com.lab.school.dto.user.UserCreateRequest;
import com.lab.school.entity.enums.UserRole;
import com.lab.school.repository.UserRepository;
import com.lab.school.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Создавать пользователей может только SUPERVISOR, поэтому в пустой системе нужен первый администратор.
 * Если ни одного SUPERVISOR нет и задан {@code APP_BOOTSTRAP_ADMIN_PASSWORD}, он создаётся при старте.
 * В демо-данных (Liquibase context=demo) администратор уже есть — bootstrap ничего не делает.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SupervisorBootstrap implements ApplicationRunner {

    private final UserRepository userRepository;
    private final UserService userService;

    @Value("${app.bootstrap.admin.username:admin}")
    private String username;
    @Value("${app.bootstrap.admin.email:admin@school.local}")
    private String email;
    @Value("${app.bootstrap.admin.password:}")
    private String password;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRole(UserRole.SUPERVISOR)) {
            return;
        }
        if (password == null || password.isBlank()) {
            log.warn("В системе нет SUPERVISOR. Задайте APP_BOOTSTRAP_ADMIN_PASSWORD, чтобы создать первого администратора.");
            return;
        }
        userService.createUser(new UserCreateRequest(username, "Администратор", email, null, UserRole.SUPERVISOR, password));
        log.info("Создан первый администратор '{}'", username);
    }
}
