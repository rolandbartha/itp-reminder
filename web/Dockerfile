# ---------- Stage 1: Build ----------
FROM gradle:8.4.0-jdk17 AS builder
COPY --chown=gradle:gradle . /app
WORKDIR /app
RUN gradle build --no-daemon

# ---------- Stage 2: Run ----------
FROM azul/zulu-openjdk:17-latest
# build/libs also holds the plain jar, so copy the Spring Boot jar by name
COPY --from=builder /app/build/libs/itpreminder.jar app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]