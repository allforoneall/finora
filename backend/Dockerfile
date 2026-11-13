# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
# The cache mount keeps downloaded dependencies between builds, so an interrupted download resumes on the next try.
# Tests need MongoDB; they run on the development PC before deploying.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -q -B -DskipTests -Daether.transport.http.retryHandler.count=5 package \
    && cp target/mark1-backend-*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 finora
USER finora
COPY --from=build /app.jar /app/app.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
