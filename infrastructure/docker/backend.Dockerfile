# syntax=docker/dockerfile:1
# Backend image: Maven build with the project wrapper -> JRE 21 runtime, non-root.
# Build context: backend/ (see infrastructure/docker-compose.yml).

FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Wrapper and POM first so the dependency layer is cached between source changes.
COPY mvnw pom.xml ./
COPY .mvn .mvn
# The wrapper may carry Windows line endings when built from a Windows checkout.
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw \
 && ./mvnw -B -ntp dependency:go-offline

COPY src src
RUN ./mvnw -B -ntp -DskipTests package \
 && cp target/command-center-*.jar /workspace/app.jar

FROM eclipse-temurin:21-jre AS runtime
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --no-create-home --shell /usr/sbin/nologin app \
 && mkdir -p /var/lib/pitscc/attachments \
 && chown -R app:app /var/lib/pitscc
WORKDIR /app
COPY --from=build --chown=app:app /workspace/app.jar /app/app.jar

USER 10001:10001
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=docker \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
