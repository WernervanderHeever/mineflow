# syntax=docker/dockerfile:1

# ---- Build stage ----------------------------------------------------------------------------
FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /workspace
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline
COPY src ./src
RUN mvn -B -ntp -DskipTests package && cp target/mineflow-backend-*.jar app.jar

# ---- Runtime stage --------------------------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S mineflow && adduser -S mineflow -G mineflow \
    && mkdir -p /app/data/documents && chown -R mineflow:mineflow /app
WORKDIR /app
COPY --from=build --chown=mineflow:mineflow /workspace/app.jar app.jar
USER mineflow
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError" \
    MINEFLOW_DOCUMENT_STORAGE_PATH=/app/data/documents
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD wget -qO- http://localhost:8080/actuator/health/liveness || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
