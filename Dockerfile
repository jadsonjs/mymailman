# Build with the same Gradle version pinned by the project wrapper.
FROM gradle:9.9.2-jdk25-alpine AS builder
WORKDIR /workspace
COPY . .
RUN ./gradlew --no-daemon clean bootJar

# Keep the runtime image small and run as an unprivileged user.
FROM amazoncorretto:25-alpine
WORKDIR /app
RUN addgroup -S mymailman && adduser -S mymailman -G mymailman
COPY --from=builder /workspace/build/libs/mymailman-*.jar /app/app.jar
USER mymailman
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
