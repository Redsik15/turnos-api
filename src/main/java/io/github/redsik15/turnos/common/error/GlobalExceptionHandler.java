package io.github.redsik15.turnos.common.error;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduce todas las excepciones a respuestas RFC 9457 (Problem Details).
 * <p>
 * Cada respuesta incluye un {@code codigo} estable para que el frontend pueda reaccionar
 * sin parsear el texto, y {@code errores} con el detalle por campo cuando falla la validación.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    /** SQLState de PostgreSQL para violación de un EXCLUDE constraint. */
    static final String EXCLUSION_VIOLATION = "23P01";
    static final String UNIQUE_VIOLATION = "23505";

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final Map<String, String> MENSAJES_CONSTRAINT = Map.of(
            "ex_turnos_profesional_sin_solapamiento", "El profesional ya tiene un turno en ese horario",
            "ex_turnos_cliente_sin_solapamiento", "Ya tenés otro turno que se superpone con ese horario",
            "uk_usuarios_email", "Ya existe un usuario con ese email",
            "uk_servicios_nombre", "Ya existe un servicio con ese nombre");

    private static final Map<Integer, String> TITULOS = Map.of(
            400, "Solicitud inválida",
            404, "Recurso no encontrado",
            405, "Método no permitido",
            406, "Formato no aceptable",
            415, "Tipo de contenido no soportado");

    @ExceptionHandler(RecursoNoEncontradoException.class)
    ProblemDetail noEncontrado(RecursoNoEncontradoException ex) {
        return problema(HttpStatus.NOT_FOUND, "Recurso no encontrado", ex.getMessage(), "RECURSO_NO_ENCONTRADO");
    }

    @ExceptionHandler(ConflictoException.class)
    ProblemDetail conflicto(ConflictoException ex) {
        return problema(HttpStatus.CONFLICT, "Conflicto", ex.getMessage(), "CONFLICTO");
    }

    @ExceptionHandler(ReglaNegocioException.class)
    ProblemDetail reglaNegocio(ReglaNegocioException ex) {
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "Regla de negocio violada", ex.getMessage(), "REGLA_NEGOCIO");
    }

    @ExceptionHandler(OperacionNoPermitidaException.class)
    ProblemDetail noPermitida(OperacionNoPermitidaException ex) {
        return problema(HttpStatus.FORBIDDEN, "Operación no permitida", ex.getMessage(), "PROHIBIDO");
    }

    @ExceptionHandler(CredencialesInvalidasException.class)
    ProblemDetail credencialesInvalidas(CredencialesInvalidasException ex) {
        return problema(HttpStatus.UNAUTHORIZED, "No autenticado", ex.getMessage(), "CREDENCIALES_INVALIDAS");
    }

    /** Lanzada por {@code @PreAuthorize}: si no la atrapamos acá, el handler genérico la convertiría en 500. */
    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail accesoDenegado(AccessDeniedException ex) {
        return problema(HttpStatus.FORBIDDEN, "Acceso denegado",
                "No tenés permisos para realizar esta operación", "PROHIBIDO");
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail noAutenticado(AuthenticationException ex) {
        return problema(HttpStatus.UNAUTHORIZED, "No autenticado", "Se requiere un token válido", "NO_AUTENTICADO");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail concurrencia(OptimisticLockingFailureException ex) {
        return problema(HttpStatus.CONFLICT, "Conflicto",
                "El recurso fue modificado por otra operación, volvé a intentarlo", "MODIFICACION_CONCURRENTE");
    }

    /**
     * Última línea de defensa: si dos requests concurrentes pasan las validaciones del servicio,
     * PostgreSQL rechaza la segunda por el EXCLUDE constraint y acá la convertimos en un 409 legible.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integridad(DataIntegrityViolationException ex) {
        PSQLException psql = buscarCausa(ex, PSQLException.class);
        String sqlState = psql != null ? psql.getSQLState() : null;
        String constraint = nombreConstraint(psql);
        if (EXCLUSION_VIOLATION.equals(sqlState) || UNIQUE_VIOLATION.equals(sqlState)) {
            log.info("Violación de constraint {} traducida a 409", constraint);
            String detalle = MENSAJES_CONSTRAINT.getOrDefault(constraint, "El recurso entra en conflicto con otro existente");
            ProblemDetail problema = problema(HttpStatus.CONFLICT, "Conflicto", detalle,
                    EXCLUSION_VIOLATION.equals(sqlState) ? "TURNO_SUPERPUESTO" : "DUPLICADO");
            problema.setProperty("constraint", constraint);
            return problema;
        }
        log.warn("Violación de integridad no mapeada (sqlState={})", sqlState, ex);
        return problema(HttpStatus.CONFLICT, "Conflicto", "Los datos entran en conflicto con el estado actual", "INTEGRIDAD");
    }

    /** Ej: {@code ?sort=campoInexistente} en un listado paginado. */
    @ExceptionHandler(PropertyReferenceException.class)
    ProblemDetail ordenInvalido(PropertyReferenceException ex) {
        return problema(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                "No se puede ordenar por '%s'".formatted(ex.getPropertyName()), "ORDEN_INVALIDO");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail inesperado(Exception ex) {
        log.error("Error no controlado", ex);
        return problema(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno",
                "Ocurrió un error inesperado. Si persiste, contactá al administrador.", "ERROR_INTERNO");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ErrorCampo> errores = ex.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::errorCampo)
                .toList();
        List<ErrorCampo> globales = ex.getBindingResult().getGlobalErrors().stream()
                .map(e -> new ErrorCampo(e.getObjectName(), e.getDefaultMessage()))
                .toList();
        List<ErrorCampo> todos = concat(errores, globales).stream()
                .sorted(java.util.Comparator.comparing(ErrorCampo::campo).thenComparing(ErrorCampo::mensaje))
                .toList();
        ProblemDetail problema = validacion(todos);
        return ResponseEntity.badRequest().body(problema);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ErrorCampo> errores = ex.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream()
                        .map(e -> new ErrorCampo(r.getMethodParameter().getParameterName(), e.getDefaultMessage())))
                .toList();
        return ResponseEntity.badRequest().body(validacion(errores));
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(@Nullable Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        // Excepciones estándar de Spring MVC (parámetro faltante, JSON mal formado, 404, 405...).
        if (body instanceof ProblemDetail problema && problema.getProperties() == null) {
            problema.setTitle(TITULOS.getOrDefault(statusCode.value(), problema.getTitle()));
            problema.setProperty("codigo", "SOLICITUD_INVALIDA");
            problema.setProperty("timestamp", Instant.now());
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private static ProblemDetail validacion(List<ErrorCampo> errores) {
        ProblemDetail problema = problema(HttpStatus.BAD_REQUEST, "Datos inválidos",
                "La solicitud tiene campos inválidos", "VALIDACION");
        problema.setProperty("errores", errores);
        return problema;
    }

    static ProblemDetail problema(HttpStatus status, String titulo, String detalle, String codigo) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, detalle);
        problema.setTitle(titulo);
        problema.setProperty("codigo", codigo);
        problema.setProperty("timestamp", Instant.now());
        return problema;
    }

    private static ErrorCampo errorCampo(FieldError error) {
        return new ErrorCampo(error.getField(), error.getDefaultMessage());
    }

    private static <T> List<T> concat(List<T> a, List<T> b) {
        return b.isEmpty() ? a : java.util.stream.Stream.concat(a.stream(), b.stream()).toList();
    }

    @Nullable
    private static String nombreConstraint(@Nullable PSQLException psql) {
        if (psql == null) {
            return null;
        }
        ServerErrorMessage mensaje = psql.getServerErrorMessage();
        return mensaje != null ? mensaje.getConstraint() : null;
    }

    @Nullable
    private static <T extends SQLException> T buscarCausa(Throwable ex, Class<T> tipo) {
        for (Throwable causa = ex; causa != null; causa = causa.getCause()) {
            if (tipo.isInstance(causa)) {
                return tipo.cast(causa);
            }
        }
        return null;
    }

    /** Detalle de un campo inválido dentro de un ProblemDetail de validación. */
    public record ErrorCampo(String campo, String mensaje) {
    }
}
