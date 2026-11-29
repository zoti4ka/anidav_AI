# Container for serving OUR OWN AI on the internet (free hosting). NOT verified here (no Docker run).
# Honest: public no-auth LocalLlmServer = risk; add auth + rate-limit + safety before public use.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY gradlew ./gradlew
COPY gradle ./gradle
COPY settings.gradle build.gradle gradle.properties ./
COPY core ./core
COPY server ./server
RUN chmod +x ./gradlew && ./gradlew :server:installDist --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/server/build/install/server /app
ENV HOST=0.0.0.0
ENV PORT=8080
EXPOSE 8080
# No secrets baked in. Pass CORPUS / CORPUS_FILE at runtime; do NOT expose no-auth publicly.
ENTRYPOINT ["/app/bin/server"]
