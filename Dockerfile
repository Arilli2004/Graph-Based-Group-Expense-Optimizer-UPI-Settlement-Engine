# Stage 1: Build executable Spring Boot JAR
FROM maven:3.9.9-eclipse-temurin-17 AS builder
WORKDIR /build
COPY pom.xml .
COPY .mvn .mvn
COPY mvnw .
RUN mvn -B dependency:go-offline
COPY src src
RUN mvn -B package -DskipTests

# Stage 2: Minimal non-root runtime
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* && \
    addgroup --system --gid 1001 splitgraph && \
    adduser --system --uid 1001 --ingroup splitgraph splitgraph
COPY --from=builder --chown=splitgraph:splitgraph /build/target/*.jar app.jar
USER splitgraph
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD curl -sf http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
