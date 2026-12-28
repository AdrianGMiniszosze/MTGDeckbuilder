# Runtime image only; build the JAR with the Maven wrapper before docker build.
# Base image pinned to the multi-arch OCI index digest (update deliberately with supply-chain checks).
FROM eclipse-temurin:21-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70

WORKDIR /app

# Apply Alpine security updates newer than the pinned base image snapshot.
RUN apk upgrade --no-cache && addgroup -S app && adduser -S app -G app
COPY --chown=app:app target/mtgdeckbuilder-*.jar /app/app.jar

EXPOSE 8080

# A production container must explicitly override this for local development.
ENV SPRING_PROFILES_ACTIVE=prod
ENV TZ=UTC
USER app
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD wget -q -O /dev/null "http://127.0.0.1:${PORT:-8080}/actuator/health" || exit 1
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
