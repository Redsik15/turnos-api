package io.github.redsik15.turnos.common.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(info = @Info(
        title = "Turnos API",
        version = "v1",
        description = """
                API REST para reservar turnos en una barbería/peluquería.

                **Cómo probarla:** hacé login en `POST /api/v1/auth/login` (con el perfil `demo` existe
                `cliente@turnos.local` / `cliente123`), copiá el `accessToken` y pegalo en **Authorize**.

                Todas las fechas se expresan en hora de Montevideo (America/Montevideo, UTC-3).
                Los errores siguen el formato RFC 9457 (Problem Details).
                """,
        contact = @Contact(name = "Giuliano Crotti", url = "https://github.com/Redsik15"),
        license = @License(name = "MIT", url = "https://opensource.org/licenses/MIT")))
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Token obtenido en /api/v1/auth/login o /api/v1/auth/register")
public class OpenApiConfig {
}
