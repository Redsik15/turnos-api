# syntax=docker/dockerfile:1

# ---------- Etapa 1: compilación ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Primero solo el pom: las dependencias quedan en una capa cacheada mientras no cambie.
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline

COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests -Djacoco.skip=true \
    && cp target/turnos-api-*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# ---------- Etapa 2: runtime ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S turnos && adduser -S turnos -G turnos

# Capas ordenadas de menos a más cambiante: un cambio de código solo reconstruye la última.
COPY --from=build --chown=turnos:turnos /build/extracted/dependencies/ ./
COPY --from=build --chown=turnos:turnos /build/extracted/spring-boot-loader/ ./
COPY --from=build --chown=turnos:turnos /build/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=turnos:turnos /build/extracted/application/ ./

USER turnos
EXPOSE 8080

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Duser.timezone=UTC"

# Si el actuator va en un puerto aparte (MANAGEMENT_PORT), el healthcheck lo sigue.
HEALTHCHECK --interval=15s --timeout=3s --start-period=40s --retries=5 \
    CMD wget -qO- "http://localhost:${MANAGEMENT_PORT:-${PORT:-8080}}/actuator/health/readiness" > /dev/null || exit 1

ENTRYPOINT ["java", "-jar", "application.jar"]
