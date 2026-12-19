# Turnos API ✂️

[![CI](https://github.com/Redsik15/turnos-api/actions/workflows/ci.yml/badge.svg)](https://github.com/Redsik15/turnos-api/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-336791?logo=postgresql&logoColor=white)
![Testcontainers](https://img.shields.io/badge/tests-Testcontainers-2496ED?logo=docker&logoColor=white)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

API REST para **reservar turnos en una barbería o peluquería**: los clientes ven los horarios libres
y reservan, los profesionales gestionan su agenda y el administrador maneja el catálogo y mira las estadísticas.

> **English summary** — Production-style REST API for booking appointments at a barbershop, built with
> **Java 21 + Spring Boot 4.2 + PostgreSQL 16**. Features JWT authentication (Spring Security OAuth2
> Resource Server, HS256), role-based access (client / professional / admin), availability calculation
> with working hours and time-off, and **double-booking prevention enforced both in the service layer and in
> the database through a PostgreSQL `EXCLUDE` constraint** (verified by a concurrency test). Errors follow
> RFC 9457 Problem Details. 121 tests (unit + integration with Testcontainers), ~94 % line coverage,
> Flyway migrations, OpenAPI/Swagger UI, Prometheus metrics (Micrometer, HTTP latency histograms and business
> counters), Docker multi-stage image, Docker Compose and GitHub Actions CI.
> Domain language is Spanish.

![Swagger UI](docs/img/swagger.png)

---

## Índice

- [Funcionalidades](#funcionalidades)
- [Stack](#stack)
- [Arquitectura](#arquitectura)
- [Modelo de datos](#modelo-de-datos)
- [Reglas de negocio](#reglas-de-negocio)
- [Endpoints](#endpoints)
- [Cómo levantarlo](#cómo-levantarlo)
- [Observabilidad](#observabilidad)
- [Tests](#tests)
- [Estructura del proyecto](#estructura-del-proyecto)
- [Decisiones técnicas](#decisiones-técnicas)
- [Roadmap](#roadmap)

## Funcionalidades

- **Registro y login con JWT.** Tres roles: `CLIENTE`, `PROFESIONAL` y `ADMIN`. El admin inicial se crea solo, a partir de la configuración.
- **Catálogo de servicios** (corte, barba, color…) con duración y precio en pesos uruguayos.
- **Profesionales** con los servicios que ofrecen, **horarios semanales** (con varios bloques por día, por ejemplo de 9 a 13 y de 14 a 19) y **bloqueos** para vacaciones o feriados.
- **Disponibilidad**: los horarios libres de un profesional para un servicio en una fecha, en intervalos configurables (15 min por defecto).
- **Turnos**: reserva, "mis turnos", cancelación con ventana mínima, agenda del profesional y registro de asistencia (`COMPLETADO` o `AUSENTE`).
- **Panel de administración**: búsqueda de turnos con filtros y paginación, y **estadísticas** (turnos por estado, ingresos estimados por mes y profesional más reservado).
- **Errores consistentes** en formato [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) con un `codigo` estable y el detalle por campo.
- **Documentación OpenAPI** con Swagger UI y autenticación Bearer integrada.
- **Observabilidad**: Actuator (`health` con probes de liveness/readiness, e `info` con datos del build), **métricas para Prometheus** (latencia HTTP con histogramas y métricas de negocio de turnos) y logs estructurados en JSON (ECS) en Docker. Ver [Observabilidad](#observabilidad).

## Stack

| Capa | Tecnología |
|---|---|
| Lenguaje | Java 21 (records, switch expressions, text blocks) |
| Framework | Spring Boot 4.2 (Web MVC, Data JPA, Validation, Security, Actuator) |
| Observabilidad | Micrometer + registro Prometheus |
| Seguridad | Spring Security OAuth2 Resource Server: JWT HS256 (Nimbus) y contraseñas con BCrypt |
| Persistencia | PostgreSQL 16, Hibernate 7, Flyway, `btree_gist` |
| Documentación | springdoc-openapi 3 (Swagger UI) |
| Tests | JUnit 5, AssertJ, MockMvc, Testcontainers 2 y JaCoCo |
| Infra | Docker (multi-stage, capas, usuario no-root), Docker Compose y GitHub Actions |

## Arquitectura

El código está organizado **por funcionalidad** (no por capa técnica). Cada paquete tiene su controller, su servicio, su repositorio y sus DTOs.
Las dependencias van en un solo sentido y no forman ciclos:

```mermaid
flowchart LR
    subgraph Cliente
        FE[Frontend / Swagger / curl]
    end

    subgraph API["turnos-api (Spring Boot)"]
        SEC[Security filter chain<br/>JWT resource server]
        subgraph MOD["Módulos"]
            AUTH[auth]
            SERV[servicio]
            PROF[profesional]
            DISP[disponibilidad]
            TURNO[turno]
            EST[estadistica]
        end
        COMMON[common<br/>config · errores · paginación]
    end

    DB[(PostgreSQL 16<br/>EXCLUDE constraints)]

    FE -->|HTTPS + Bearer token| SEC --> MOD
    TURNO --> DISP --> PROF --> SERV
    PROF --> AUTH
    TURNO --> AUTH
    MOD --> COMMON
    MOD -->|JPA / JDBC| DB
```

Dentro de cada módulo:

```mermaid
flowchart LR
    C[Controller<br/>DTOs record + Bean Validation] --> S[Service<br/>transacciones y permisos]
    S --> D[Dominio<br/>Turno.cancelar · CalculadoraDisponibilidad]
    S --> R[Repository<br/>Spring Data JPA / JdbcClient]
```

Las reglas importantes viven en **código de dominio puro**, sin Spring: `CalculadoraDisponibilidad` y los métodos `cancelar` y `registrarAsistencia` de `Turno`. Por eso se pueden testear en milisegundos y es difícil saltearlas desde otro lugar del código.

## Modelo de datos

```mermaid
erDiagram
    USUARIOS ||--o| PROFESIONALES : "es"
    USUARIOS ||--o{ TURNOS : "reserva (cliente)"
    PROFESIONALES ||--o{ TURNOS : "atiende"
    SERVICIOS ||--o{ TURNOS : "de tipo"
    PROFESIONALES }o--o{ SERVICIOS : "ofrece (profesional_servicio)"
    PROFESIONALES ||--o{ HORARIOS_LABORALES : "trabaja"
    PROFESIONALES ||--o{ BLOQUEOS : "no atiende"

    USUARIOS {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar nombre
        varchar rol "CLIENTE | PROFESIONAL | ADMIN"
        timestamptz created_at
    }
    SERVICIOS {
        bigint id PK
        varchar nombre UK
        int duracion_minutos
        numeric precio "UYU"
        boolean activo
    }
    PROFESIONALES {
        bigint id PK
        bigint usuario_id FK, UK
        varchar nombre
        varchar bio
        boolean activo
    }
    HORARIOS_LABORALES {
        bigint id PK
        bigint profesional_id FK
        varchar dia_semana "LUNES..DOMINGO"
        time hora_inicio
        time hora_fin
    }
    BLOQUEOS {
        bigint id PK
        bigint profesional_id FK
        timestamptz desde
        timestamptz hasta
        varchar motivo
    }
    TURNOS {
        bigint id PK
        bigint cliente_id FK
        bigint profesional_id FK
        bigint servicio_id FK
        timestamptz inicio
        timestamptz fin
        varchar estado "RESERVADO | CANCELADO | COMPLETADO | AUSENTE"
        numeric precio "precio al reservar"
        bigint version "optimistic locking"
    }
```

El esquema está en [`V1__esquema_inicial.sql`](src/main/resources/db/migration/V1__esquema_inicial.sql).

## Reglas de negocio

| Regla | Dónde se valida | Respuesta |
|---|---|---|
| El turno tiene que entrar completo en un bloque del horario laboral del día | `CalculadoraDisponibilidad` | 422 |
| No puede caer dentro de un bloqueo (vacaciones, feriado) | `CalculadoraDisponibilidad` | 422 |
| No se puede reservar en el pasado | `CalculadoraDisponibilidad` | 422 |
| El profesional tiene que ofrecer el servicio, y ambos tienen que estar activos | `DisponibilidadService` | 422 |
| **Un profesional no puede tener dos turnos superpuestos** | Servicio **y** `EXCLUDE` constraint en PostgreSQL | 409 |
| **Un cliente no puede tener dos turnos superpuestos** (aunque sean con distintos profesionales) | Servicio **y** `EXCLUDE` constraint en PostgreSQL | 409 |
| El cliente puede cancelar hasta **2 h antes** (configurable con `RESERVAS_VENTANA_CANCELACION`) | `Turno.cancelar` | 422 |
| El profesional del turno y el admin pueden cancelar en cualquier momento | `TurnoService` | — |
| Solo el profesional del turno o un admin marcan `COMPLETADO` / `AUSENTE`, y solo una vez que el turno empezó | `Turno.registrarAsistencia` | 403 / 422 |
| Un turno cancelado, completado o ausente no cambia más de estado | `Turno` | 409 |
| No se puede crear un bloqueo sobre turnos ya reservados | `ProfesionalService` | 409 |
| Los bloques horarios de un mismo día no se pueden superponer | `ProfesionalService` | 422 |

- Los intervalos son **semiabiertos** `[inicio, fin)`: un turno de 10:00 a 10:30 y otro de 10:30 a 11:00 no se pisan.
- **Zona horaria**: el negocio trabaja en `America/Montevideo`. Las fechas que llegan sin offset (`2027-03-02T10:00:00`) se interpretan en esa zona, las respuestas siempre incluyen el offset (`-03:00`) y en la base se guarda `timestamptz`.
- El turno guarda el **precio del servicio al momento de reservar**: si después cambia el precio, el historial y las estadísticas no se alteran.

## Endpoints

Todos bajo `/api/v1`. 🔓 público · 👤 cliente · 💈 profesional · 🛡️ admin.

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/auth/register` | 🔓 | Registro de cliente (devuelve token) |
| POST | `/auth/login` | 🔓 | Login, devuelve JWT |
| GET | `/auth/me` | autenticado | Usuario actual |
| GET | `/servicios` | 🔓 | Servicios activos (`?incluirInactivos=true`) |
| GET | `/servicios/{id}` | 🔓 | Detalle de servicio |
| POST · PUT · DELETE | `/servicios[/{id}]` | 🛡️ | Alta, modificación y baja lógica |
| GET | `/profesionales` | 🔓 | Profesionales activos con sus servicios (`?servicioId=`) |
| GET | `/profesionales/{id}` | 🔓 | Detalle de profesional |
| GET | `/profesionales/me` | 💈 | Mi perfil de profesional |
| POST · PUT · DELETE | `/profesionales[/{id}]` | 🛡️ | Alta (crea también el usuario), modificación y baja lógica |
| GET | `/profesionales/{id}/horarios` | 🔓 | Agenda semanal |
| PUT | `/profesionales/{id}/horarios` | 🛡️ 💈 (propio) | Reemplaza la agenda semanal |
| GET · POST | `/profesionales/{id}/bloqueos` | 🛡️ 💈 (propio) | Bloqueos vigentes / nuevo bloqueo |
| DELETE | `/profesionales/{id}/bloqueos/{bloqueoId}` | 🛡️ 💈 (propio) | Eliminar bloqueo |
| GET | `/profesionales/{id}/disponibilidad?fecha=&servicioId=` | 🔓 | **Horarios libres** |
| POST | `/turnos` | 👤 | **Reservar turno** |
| GET | `/turnos/mios` | 👤 | Mis turnos (paginado, `?estado=`) |
| GET | `/turnos/{id}` | participantes / 🛡️ | Detalle de turno |
| PATCH | `/turnos/{id}/cancelar` | 👤 (propio) 💈 (propio) 🛡️ | Cancelar |
| PATCH | `/turnos/{id}/estado` | 💈 (propio) 🛡️ | Marcar `COMPLETADO` / `AUSENTE` |
| GET | `/profesionales/me/agenda?desde=&hasta=` | 💈 | Mi agenda |
| GET | `/turnos?estado=&profesionalId=&clienteId=&desde=&hasta=&page=&size=&sort=` | 🛡️ | Búsqueda con filtros |
| GET | `/admin/estadisticas` | 🛡️ | Estadísticas |

Además: `GET /actuator/health`, `GET /actuator/info`, `GET /actuator/prometheus`, `GET /swagger-ui.html` y `GET /v3/api-docs`.

Ejemplo de error:

```json
{
  "title": "Conflicto",
  "status": 409,
  "detail": "El profesional ya tiene un turno en ese horario",
  "codigo": "TURNO_SUPERPUESTO",
  "constraint": "ex_turnos_profesional_sin_solapamiento",
  "timestamp": "2026-12-18T22:12:52.268Z"
}
```

## Cómo levantarlo

### Opción 1: Docker Compose (recomendada)

Solo necesitás Docker.

```bash
git clone https://github.com/Redsik15/turnos-api.git
cd turnos-api
cp .env.example .env          # en producción, cambiá JWT_SECRET y las contraseñas
docker compose up --build
```

- API: <http://localhost:8080>
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- Health: <http://localhost:8080/actuator/health>

Con `SPRING_PROFILES_ACTIVE=demo` (el valor por defecto en `.env.example`) se cargan datos de ejemplo:

| Rol | Email | Contraseña |
|---|---|---|
| Admin | `admin@turnos.local` | `admin12345` |
| Profesional | `nico@turnos.local` / `sofi@turnos.local` | `profesional123` |
| Cliente | `cliente@turnos.local` / `diego@turnos.local` | `cliente123` |

### Probar el flujo con curl

```bash
# 1. Login como cliente y guardar el token (requiere jq)
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"cliente@turnos.local","password":"cliente123"}' | jq -r .accessToken)

# 2. Ver horarios libres de Nico (id 1) para "Corte clásico" (id 1) un martes futuro
curl -s "localhost:8080/api/v1/profesionales/1/disponibilidad?fecha=2027-03-02&servicioId=1" | jq '.slots[0:3]'

# 3. Reservar
curl -s -X POST localhost:8080/api/v1/turnos \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"profesionalId":1,"servicioId":1,"inicio":"2027-03-02T15:00:00"}' | jq

# 4. Reservar el mismo horario otra vez → 409 Conflict
curl -s -X POST localhost:8080/api/v1/turnos \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"profesionalId":1,"servicioId":1,"inicio":"2027-03-02T15:00:00"}' | jq

# 5. Mis turnos
curl -s localhost:8080/api/v1/turnos/mios -H "Authorization: Bearer $TOKEN" | jq
```

En [`docs/http/turnos-api.http`](docs/http/turnos-api.http) hay una colección con todos los endpoints, lista para usar desde IntelliJ o desde VS Code (REST Client).

### Opción 2: correrlo local

Requiere Java 21 y un PostgreSQL 16 (por ejemplo, `docker compose up -d postgres`):

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

Variables de entorno soportadas: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `JWT_EXPIRACION`,
`ADMIN_EMAIL`, `ADMIN_PASSWORD`, `RESERVAS_VENTANA_CANCELACION` (ej. `2h`), `RESERVAS_GRANULARIDAD` (ej. `15m`), `PORT`
y `MANAGEMENT_PORT` (puerto del Actuator; por defecto el mismo que la API).

## Observabilidad

La API expone métricas en formato Prometheus con Micrometer. El stack que las recolecta y grafica
(Prometheus + Grafana) vive en [**homelab-monitoring**](https://github.com/Redsik15/homelab-monitoring).

| Endpoint | Para qué |
|---|---|
| `GET /actuator/health` | Estado general (incluye la base de datos) |
| `GET /actuator/health/liveness` · `/readiness` | Probes para Docker / Kubernetes |
| `GET /actuator/info` | Versión y datos del build |
| `GET /actuator/prometheus` | Scrape de Prometheus |

El resto de los endpoints del Actuator (`env`, `beans`, `metrics`, `heapdump`, `loggers`…) **no se exponen**.

**Métricas** (todas con la etiqueta `application="turnos-api"`):

| Métrica | Tipo | Etiquetas | Qué mide |
|---|---|---|---|
| `http_server_requests_seconds_bucket` / `_count` / `_sum` | histograma | `method`, `uri`, `status`, `outcome`, `exception` | Latencia y tráfico HTTP. Con buckets de 5 ms a 10 s para calcular percentiles |
| `turnos_reservados_total` | counter | — | Turnos reservados con éxito (se cuenta al confirmar la transacción) |
| `turnos_cancelados_total` | counter | `cancelado_por` = `cliente` · `profesional` · `admin` | Turnos cancelados |
| `turnos_reserva_rechazada_total` | counter | `motivo` = `en_el_pasado` · `fuera_de_horario` · `bloqueo_agenda` · `profesional_ocupado` · `cliente_superpuesto` · `concurrencia` · `profesional_o_servicio_no_disponible` | Intentos de reserva rechazados |
| `jvm_*`, `process_*`, `hikaricp_*`, `logback_events_total`… | varios | | JVM, pool de conexiones y logs (automáticas de Spring Boot) |

Algunas consultas PromQL:

```promql
# p95 de latencia por endpoint (últimos 5 min)
histogram_quantile(0.95, sum by (le, uri) (rate(http_server_requests_seconds_bucket{application="turnos-api"}[5m])))

# Tasa de errores 5xx
sum(rate(http_server_requests_seconds_count{application="turnos-api", outcome="SERVER_ERROR"}[5m]))

# Reservas en la última hora y rechazos por motivo
increase(turnos_reservados_total[1h])
sum by (motivo) (increase(turnos_reserva_rechazada_total[1h]))
```

> ⚠️ **Seguridad.** `/actuator/health/**`, `/actuator/info` y `/actuator/prometheus` son públicos (sin JWT) para que
> Prometheus y los healthchecks puedan consultarlos. En producción conviene separar el Actuator en otro puerto
> con `MANAGEMENT_PORT=8081` y **no publicar ese puerto** fuera de la red interna donde corre Prometheus
> (o protegerlo con un proxy). Las métricas no incluyen datos personales, pero sí revelan volumen de uso y rutas.

## Tests

```bash
./mvnw verify        # necesita Docker corriendo (Testcontainers)
```

- **121 tests**: unitarios de las reglas puras e integración end-to-end contra un PostgreSQL 16 real en Testcontainers.
- **Cobertura de líneas: ~94 %** (JaCoCo). El build falla si baja del 80 %. El reporte queda en `target/site/jacoco/index.html` y en CI se publica como artifact.
- Los tests de integración usan un **reloj controlable** (`Clock` inyectado), así que las reglas que dependen de "ahora" (ventana de cancelación, turnos pasados, marcar asistencia) se prueban de forma determinística.

| Suite | Qué cubre |
|---|---|
| `CalculadoraDisponibilidadTest`, `IntervaloTest` | Slots por granularidad, varios bloques por día, bloqueos, ocupados, horarios pasados y bordes de intervalos |
| `TurnoTest` | Ventana de cancelación, cancelación por staff y transiciones de estado válidas e inválidas |
| `AuthIntegrationTest` | Registro, login, BCrypt, 401 sin token, token vencido, firmado con otra clave o de otro emisor, y endpoints públicos |
| `CatalogoIntegrationTest` | CRUD de servicios y profesionales, horarios, bloqueos y permisos 401/403 |
| `TurnoIntegrationTest` | Reserva, disponibilidad, 409 por superposición (profesional y cliente), 422 por reglas, cancelación, agenda, filtros, paginación y estadísticas |
| `ObservabilidadIntegrationTest` | Probes y `/actuator/prometheus` públicos, histograma HTTP, contadores de negocio (reservas, cancelaciones y rechazos por motivo) y que el resto del Actuator no esté expuesto |
| `SolapamientoConcurrenteIntegrationTest` | **EXCLUDE constraint** probado con SQL directo, **8 reservas simultáneas del mismo horario → 1 × 201 y 7 × 409**, y el mapeo del error de la base a 409 |

## Estructura del proyecto

```
src/main/java/io/github/redsik15/turnos
├── auth/            Usuario, roles, JWT, SecurityConfig, registro/login, admin inicial
├── servicio/        Catálogo de servicios
├── profesional/     Profesionales, horarios laborales y bloqueos
├── disponibilidad/  CalculadoraDisponibilidad (dominio puro) + consulta de horarios libres
├── turno/           Turno (con sus reglas de estado), reserva, cancelación, agenda y búsqueda
├── estadistica/     Reportes para admin (SQL de agregación)
├── demo/            Datos de ejemplo (perfil "demo")
└── common/          Configuración, manejo global de errores, paginación y métricas de negocio
src/main/resources
├── application.yml
└── db/migration/    Migraciones Flyway
src/test/java/...    Tests unitarios e integración (support/ = Testcontainers + reloj de test)
docs/                Colección .http y capturas
```

## Decisiones técnicas

**¿Por qué un `EXCLUDE` constraint además de validar en el servicio?**
Validar en Java ("¿hay otro turno en ese rango?") y después insertar tiene una condición de carrera: dos requests simultáneas pueden pasar la validación antes de que cualquiera de las dos guarde. Con un `UNIQUE` no alcanza, porque lo que no se tiene que repetir no es un valor sino un **rango que se superpone**. PostgreSQL lo resuelve con:

```sql
CONSTRAINT ex_turnos_profesional_sin_solapamiento EXCLUDE USING gist (
    profesional_id WITH =,
    tstzrange(inicio, fin, '[)') WITH &&
) WHERE (estado <> 'CANCELADO')
```

(`btree_gist` permite combinar el `=` sobre el id con el `&&` sobre rangos). La validación en el servicio se mantiene para devolver mensajes claros en el caso normal. La base es la garantía final, y su error (`SQLState 23P01`) se traduce a un **409** legible en `GlobalExceptionHandler`. Hay un test que lanza 8 reservas en paralelo para comprobarlo.

**¿Por qué JWT con el Resource Server de Spring y no un filtro propio?**
El soporte OAuth2 Resource Server de Spring Security ya valida firma, vencimiento y emisor, extrae las authorities y devuelve el `WWW-Authenticate` correcto. Escribir un `OncePerRequestFilter` a mano es código de seguridad propio con más superficie para errores. La API emite tokens con `NimbusJwtEncoder` (HS256, clave simétrica desde la configuración). Si mañana se usa un proveedor de identidad externo (Keycloak, Auth0, Cognito), alcanza con cambiar el `JwtDecoder` por uno basado en JWKS.

**Otras decisiones**
- **Records para todos los DTOs**, con Bean Validation. Las entidades nunca salen de la capa de servicio. Los mappers son manuales: son pocos y quedan explícitos, así que MapStruct no aportaba mucho.
- **ProblemDetail (RFC 9457)** para todos los errores, incluso los 401/403 que se generan en los filtros de seguridad, con un `codigo` estable para el frontend y `errores[]` por campo.
- **Baja lógica** de servicios y profesionales para no romper el historial de turnos.
- **`@Version` (optimistic locking)** en `Turno`: si un profesional marca asistencia mientras el cliente cancela, una de las dos operaciones recibe 409 en lugar de pisar a la otra.
- **`open-in-view: false`** y `@EntityGraph` en las consultas que devuelven relaciones, para evitar consultas N+1 y lazy loading fuera de la transacción.
- **SQL nativo (`JdbcClient`) para los reportes y para leer la ocupación**: son agregaciones, no necesitan entidades, y así el módulo de disponibilidad no depende del de turnos.
- **Spring Boot 4** (Jackson 3, starters modulares y Testcontainers 2), la versión estable más reciente.

## Roadmap

- [ ] Frontend en React (reserva en 3 pasos y panel del profesional)
- [ ] Recordatorios por email y WhatsApp (24 h antes del turno)
- [ ] Refresh tokens y recuperación de contraseña
- [ ] Deploy (Render, Railway o Fly.io, con PostgreSQL gestionado) y entorno de demo público
- [ ] Turnos recurrentes y lista de espera
- [x] Métricas con Micrometer y Prometheus (dashboards en [homelab-monitoring](https://github.com/Redsik15/homelab-monitoring))
- [ ] Trazas con OpenTelemetry
- [ ] Rate limiting en login y registro

---

Hecho por **Giuliano Crotti**, estudiante de Desarrollo de Software en Uruguay 🇺🇾 · [GitHub](https://github.com/Redsik15)
