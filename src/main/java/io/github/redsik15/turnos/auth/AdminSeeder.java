package io.github.redsik15.turnos.auth;

import io.github.redsik15.turnos.common.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Garantiza que exista el administrador configurado en {@code app.admin.*} (idempotente). */
@Component
@Order(0)
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UsuarioRepository usuarios;
    private final AuthService authService;
    private final AppProperties.Admin admin;

    public AdminSeeder(UsuarioRepository usuarios, AuthService authService, AppProperties properties) {
        this.usuarios = usuarios;
        this.authService = authService;
        this.admin = properties.admin();
    }

    @Override
    public void run(ApplicationArguments args) {
        if (usuarios.existsByEmail(Usuario.normalizarEmail(admin.email()))) {
            return;
        }
        authService.crearUsuario(admin.email(), admin.password(), admin.nombre(), Rol.ADMIN);
        log.info("Administrador inicial creado ({})", admin.email());
    }
}
