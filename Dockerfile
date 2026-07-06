# ─────────────────────────────────────────────────────────────
# Stage 1: build
# ─────────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /build

# Copy dependency descriptors first (layer cache optimisation)
COPY pom.xml .
COPY .mvn/ .mvn/
COPY mvnw .

RUN chmod +x mvnw && \
    ./mvnw dependency:go-offline -q

# Copy sources and build
COPY src/ src/

RUN ./mvnw package -DskipTests -q && \
    mkdir -p target/dependency && \
    (cd target/dependency; jar -xf ../*.jar)

# ─────────────────────────────────────────────────────────────
# Stage 2: runtime
# ─────────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS runtime

# Non-root user for security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

WORKDIR /app

ARG DEPENDENCY=/build/target/dependency

COPY --from=builder ${DEPENDENCY}/BOOT-INF/lib        ./lib
COPY --from=builder ${DEPENDENCY}/META-INF             ./META-INF
COPY --from=builder ${DEPENDENCY}/BOOT-INF/classes     .

# Health-check script
COPY --from=builder /build/src/main/resources/healthcheck.sh /healthcheck.sh
RUN chmod +x /healthcheck.sh || true

USER appuser

EXPOSE 8080

# Enable virtual threads; set GC tuned for containerised JVM
ENV JAVA_OPTS="-Xms256m -Xmx512m \
    -XX:+UseZGC \
    -Dspring.threads.virtual.enabled=true \
    -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", \
  "java ${JAVA_OPTS} \
    -cp .:lib/* \
    com.xebia.lms.learningdelivery.LearningDeliveryServiceApplication"]

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
  CMD wget -qO- http://localhost:8080/actuator/health || exit 1
