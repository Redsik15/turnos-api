package io.github.redsik15.turnos.auth;

import io.github.redsik15.turnos.common.config.AppProperties;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Emite los JWT firmados con HS256. La validación la hace el resource server de Spring Security. */
@Service
public class JwtService {

    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_EMAIL = "email";
    public static final String CLAIM_NOMBRE = "nombre";

    private final JwtEncoder encoder;
    private final AppProperties.Jwt config;

    public JwtService(JwtEncoder encoder, AppProperties properties) {
        this.encoder = encoder;
        this.config = properties.jwt();
    }

    public TokenEmitido emitir(Usuario usuario) {
        // El vencimiento usa el reloj real (no el de negocio) porque lo valida el decoder con Instant.now().
        Instant ahora = Instant.now();
        Instant expira = ahora.plus(config.expiracion());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(config.issuer())
                .subject(usuario.getId().toString())
                .issuedAt(ahora)
                .expiresAt(expira)
                .claim(CLAIM_EMAIL, usuario.getEmail())
                .claim(CLAIM_NOMBRE, usuario.getNombre())
                .claim(CLAIM_ROLES, List.of(usuario.getRol().name()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenEmitido(token, config.expiracion().toSeconds(), expira);
    }

    public record TokenEmitido(String valor, long expiraEnSegundos, Instant expiraEn) {
    }
}
