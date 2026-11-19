package com.lab.school.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    @Bean
    public OpenAPI schoolOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("User Service API")
                        .version("3.0.0")
                        .description("Пользователи, классы, предметы, учителя, ученики, родители. "
                                + "Все методы требуют JWT (POST /api/auth/login). Требуемые роли указаны в описании "
                                + "каждого метода."))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
