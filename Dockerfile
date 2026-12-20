# Build with the same Gradle version pinned by the project wrapper.
# docker build -t mymailman:latest .
FROM gradle:9.9.2-jdk25-alpine AS builder
WORKDIR /workspace
COPY . .
RUN ./gradlew --no-daemon clean bootJar

# Keep the runtime image small and run as an unprivileged user.
# docker run -d --name mymailman  -p 8081:8081  --env-file mymailman.env   mymailman:latest
FROM amazoncorretto:25-alpine
WORKDIR /app
RUN addgroup -S mymailman && adduser -S mymailman -G mymailman
COPY --from=builder /workspace/build/libs/mymailman-*.jar /app/app.jar
USER mymailman
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
