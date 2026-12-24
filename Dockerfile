# The backend API. Build from the repository root: docker build -t bball-maps-api .
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts gradle.properties ./
COPY gradle gradle
COPY backend backend
RUN ./gradlew --no-daemon -PbackendOnly :backend:installDist

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app \
    && mkdir -p /data/raw && chown -R app /data
COPY --from=build /src/backend/build/install/backend /app
USER app
WORKDIR /app
ENV APP_ENV=production \
    RAW_DIR=/data/raw \
    PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["/app/bin/backend"]
CMD ["serve"]
