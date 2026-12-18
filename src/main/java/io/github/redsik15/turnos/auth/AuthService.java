package io.github.redsik15.turnos.auth;

import io.github.redsik15.turnos.auth.AuthDtos.LoginRequest;
import io.github.redsik15.turnos.auth.AuthDtos.RegistroRequest;
import io.github.redsik15.turnos.auth.AuthDtos.TokenResponse;
import io.github.redsik15.turnos.auth.AuthDtos.UsuarioResponse;
import io.github.redsik15.turnos.common.error.ConflictoException;
import io.github.redsik15.turnos.common.error.CredencialesInvalidasException;
import io.github.redsik15.turnos.common.error.RecursoNoEncontradoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UsuarioRepository usuarios, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /** El registro público siempre crea clientes: profesionales y admins los da de alta un admin. */
    @Transactional
    public TokenResponse registrar(RegistroRequest request) {
        Usuario usuario = crearUsuario(request.email(), request.password(), request.nombre(), Rol.CLIENTE);
        log.info("Nuevo cliente registrado id={}", usuario.getId());
        return token(usuario);
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        Usuario usuario = usuarios.findByEmail(Usuario.normalizarEmail(request.email()))
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(CredencialesInvalidasException::new);
        return token(usuario);
    }

    @Transactional(readOnly = true)
    public UsuarioResponse me(Long usuarioId) {
        return usuarios.findById(usuarioId)
                .map(UsuarioResponse::de)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario", usuarioId));
    }

    /** Alta de usuario reutilizada por el registro, el alta de profesionales y los seeders. */
    @Transactional
    public Usuario crearUsuario(String email, String password, String nombre, Rol rol) {
        String normalizado = Usuario.normalizarEmail(email);
        if (usuarios.existsByEmail(normalizado)) {
            throw new ConflictoException("Ya existe un usuario con ese email");
        }
        return usuarios.save(new Usuario(normalizado, passwordEncoder.encode(password), nombre.trim(), rol));
    }

    private TokenResponse token(Usuario usuario) {
        JwtService.TokenEmitido token = jwtService.emitir(usuario);
        return new TokenResponse(token.valor(), "Bearer", token.expiraEnSegundos(), token.expiraEn(),
                UsuarioResponse.de(usuario));
    }
}
