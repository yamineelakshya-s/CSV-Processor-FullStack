# ============================================================================
# Multi-stage Dockerfile for CSV Processor Full-Stack (Java 21 + Spring Boot)
# Serves both REST APIs (/api/csv/**) and static frontend (/app/frontend)
# on a single public origin using the hosting provider's PORT variable.
# ============================================================================

# ---------- Stage 1: Build with Maven & JDK 21 ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY backend/pom.xml ./pom.xml
RUN mvn -B dependency:go-offline

COPY backend/src ./src
RUN mvn -B clean package -DskipTests

# ---------- Stage 2: Runtime with slim JRE 21 ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# Create non-root runtime user and persistent data directories
RUN groupadd --system appgroup && useradd --system --gid appgroup appuser \
    && mkdir -p /app/data/uploads /app/data/exports \
    && chown -R appuser:appgroup /app

COPY --from=build --chown=appuser:appgroup /build/target/csv-processor-backend-1.0.0.jar /app/app.jar
COPY --chown=appuser:appgroup frontend /app/frontend
COPY --chown=appuser:appgroup database/schema.sql /app/database/schema.sql

USER appuser

ENV SPRING_PROFILES_ACTIVE=prod \
    PORT=8080 \
    UPLOADS_DIR=/app/data/uploads \
    EXPORTS_DIR=/app/data/exports \
    FRONTEND_DIR=/app/frontend

EXPOSE 8080

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
