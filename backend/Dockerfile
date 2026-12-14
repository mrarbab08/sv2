# =============================================================
# Production Dockerfile — Simplify Server Phase 2
# Spring Boot 4.0.6 | Java 25 | Maven | SQL Server
# Multi-stage build: build → slim runtime image
# =============================================================

# ---- Stage 1: Build ----
FROM eclipse-temurin:25-jdk-jammy AS builder

ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update && apt-get install -y --no-install-recommends maven \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /build

# Copy POM first for dependency layer caching
COPY pom.xml .
RUN mvn dependency:go-offline -B --no-transfer-progress

# Copy source and build fat JAR
COPY src ./src
RUN mvn package -DskipTests -B --no-transfer-progress

# ---- Stage 2: Runtime ----
FROM eclipse-temurin:25-jdk-jammy AS runtime

ENV SPRING_PROFILES_ACTIVE=prod

RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# Create non-root user (security best practice)
RUN groupadd --system --gid 1001 appgroup \
    && useradd --system --uid 1001 --gid appgroup --no-create-home --shell /bin/false appuser

WORKDIR /app

# Copy fat JAR from build stage
COPY --from=builder /build/target/s-implify-server-phase2-1.0.0.jar app.jar

# Tighten permissions
RUN chown appuser:appgroup app.jar

USER appuser

EXPOSE 8080

# Container-aware JVM: let Spring Boot pick up PORT env, use G1GC, 75% RAM
ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:MaxRAMPercentage=75.0", \
  "-XX:InitialRAMPercentage=50.0", \
  "-XX:+UseG1GC", \
  "-XX:+ExitOnOutOfMemoryError", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "app.jar"]
