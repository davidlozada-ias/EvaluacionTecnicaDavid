# syntax=docker/dockerfile:1

# ==========================================
# ETAPA 1: COMPILACIÓN
# ==========================================
FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /app

RUN mkdir -p /app/data

# Copiar el proyecto completo
COPY . .

# Permisos de ejecución para Gradle
RUN chmod +x ./gradlew

# Compilar utilizando caché persistente
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew bootJar --no-daemon -x test

# ==========================================
# ETAPA 2: EJECUCIÓN
# ==========================================
FROM eclipse-temurin:21-jre-alpine

# Crear usuario sin privilegios
RUN addgroup -S appgroup && \
    adduser -S appuser -G appgroup

WORKDIR /app

# Copiar el JAR generado
COPY --from=builder --chown=appuser:appgroup \
    /app/applications/app-service/build/libs/*.jar \
    /app/app.jar

RUN chown -R appuser:appgroup /app/data

# Configuración JVM
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError -XX:+HeapDumpOnOutOfMemoryError"

USER appuser

EXPOSE 8080

ENTRYPOINT ["/bin/sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]