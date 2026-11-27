# syntax=docker/dockerfile:1
# Build stage: compile and package with the Maven wrapper (tests run in CI / locally, not in the image build).
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src/ src/
RUN ./mvnw -B -q -DskipTests package && cp target/*.jar app.jar

# Runtime stage: JRE only, non-root user.
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 --no-create-home appuser
WORKDIR /app
COPY --from=build /build/app.jar app.jar
USER appuser
EXPOSE 8080
# All configuration (DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET, AI_SERVICE_URL, ...) comes from the environment.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
