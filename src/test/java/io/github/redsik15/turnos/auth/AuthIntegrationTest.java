package io.github.redsik15.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.redsik15.turnos.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class AuthIntegrationTest extends IntegrationTest {

    @Test
    void registroDevuelveTokenUsableYCreaUnCliente() throws Exception {
        String respuesta = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("nombre", "Martina Pérez", "email", "Martina@Example.com",
                                "password", "unaClaveSegura1"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(28800))
                .andExpect(jsonPath("$.usuario.rol").value("CLIENTE"))
                .andExpect(jsonPath("$.usuario.email").value("martina@example.com"))
                .andReturn().getResponse().getContentAsString();
        String token = leer(respuesta).get("accessToken").asString();

        mvc.perform(conToken(get("/api/v1/auth/me"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Martina Pérez"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void laContrasenaSeGuardaHasheadaConBCrypt() throws Exception {
        nuevoCliente("Ana Gomez");

        String hash = jdbc.queryForObject("select password_hash from usuarios where email = 'ana.gomez@test.uy'",
                String.class);
        assertThat(hash).startsWith("$2a$").doesNotContain("password123");
    }

    @Test
    void registroConEmailExistenteDevuelve409() throws Exception {
        nuevoCliente("Ana Gomez");

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("nombre", "Otra Ana", "email", "ANA.GOMEZ@test.uy",
                                "password", "password123"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ya existe un usuario con ese email"));
    }

    @Test
    void registroInvalidoDevuelveProblemDetailConErroresPorCampo() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("nombre", "", "email", "no-es-email", "password", "corta"))))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Type", containsString("application/problem+json")))
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores", hasSize(3)))
                .andExpect(jsonPath("$.errores[0].campo").value("email"))
                .andExpect(jsonPath("$.errores[1].campo").value("nombre"))
                .andExpect(jsonPath("$.errores[2].campo").value("password"));
    }

    @Test
    void loginConCredencialesValidasDevuelveToken() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("email", ADMIN_EMAIL, "password", ADMIN_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.usuario.rol").value("ADMIN"));
    }

    @Test
    void loginConPasswordIncorrectaDevuelve401() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("email", ADMIN_EMAIL, "password", "incorrecta"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
    }

    @Test
    void loginConEmailInexistenteDevuelveElMismo401() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("email", "nadie@test.uy", "password", "loquesea123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email o contraseña incorrectos"));
    }

    @Test
    void endpointProtegidoSinTokenDevuelve401ConProblemDetail() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"))
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }

    @Test
    void tokenMalformadoDevuelve401() throws Exception {
        mvc.perform(conToken(get("/api/v1/auth/me"), "esto.no.es-un-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenFirmadoConOtraClaveDevuelve401() throws Exception {
        String falso = firmar("otra-clave-distinta-de-la-real-de-32-bytes", "turnos-api", Instant.now().plusSeconds(600));

        mvc.perform(conToken(get("/api/v1/auth/me"), falso))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenVencidoDevuelve401() throws Exception {
        String vencido = firmar("secreto-de-tests-con-mas-de-32-caracteres", "turnos-api",
                Instant.now().minusSeconds(3600));

        mvc.perform(conToken(get("/api/v1/auth/me"), vencido))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenDeOtroEmisorDevuelve401() throws Exception {
        String ajeno = firmar("secreto-de-tests-con-mas-de-32-caracteres", "otro-emisor",
                Instant.now().plusSeconds(600));

        mvc.perform(conToken(get("/api/v1/auth/me"), ajeno))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void swaggerYHealthSonPublicos() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/v1/turnos']", notNullValue()));
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/env"))
                .andExpect(status().is(not(200)));
    }

    private static String firmar(String secreto, String emisor, Instant expira) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject("1")
                .issuedAt(expira.minusSeconds(7200))
                .expiresAt(expira)
                .claim("roles", List.of("ADMIN"))
                .claim("email", ADMIN_EMAIL)
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
