package com.lab.auth.api;

import com.lab.auth.service.AuthService;
import com.lab.common.security.AuthenticatedUser;
import com.lab.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "Аутентификация и выпуск JWT")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "Вход: логин + пароль -> JWT",
            description = "Доступ: без токена. Неверная пара логин/пароль -> 401 (без уточнения, что именно неверно).")
    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(authService.login(request));
    }

    @Operation(summary = "Кто я (данные из токена)", description = "Доступ: любой аутентифицированный пользователь.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/me")
    public MeResponse me() {
        AuthenticatedUser user = CurrentUser.get();
        return new MeResponse(user.id(), user.username(), user.roles());
    }
}
