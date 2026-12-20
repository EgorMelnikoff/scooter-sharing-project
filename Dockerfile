FROM eclipse-temurin:21-jdk-alpine AS build
ARG SERVICE_NAME
WORKDIR /workspace

COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY events-contract/pom.xml events-contract/pom.xml
COPY audit-service/pom.xml audit-service/pom.xml
COPY scooter-service/pom.xml scooter-service/pom.xml
COPY recommendation-service/pom.xml recommendation-service/pom.xml
COPY gateway-service/pom.xml gateway-service/pom.xml

RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw -B -ntp -pl "${SERVICE_NAME}" -am dependency:resolve || true

COPY events-contract/src events-contract/src
COPY audit-service/src audit-service/src
COPY scooter-service/src scooter-service/src
COPY recommendation-service/src recommendation-service/src
COPY gateway-service/src gateway-service/src

RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw -B -ntp -pl "${SERVICE_NAME}" -am package -DskipTests

FROM eclipse-temurin:21-jre-alpine
ARG SERVICE_NAME
RUN addgroup -S app && adduser -S -G app app \
    && mkdir -p /var/log/course \
    && chown -R app:app /var/log/course
WORKDIR /app
COPY --from=build --chown=app:app /workspace/${SERVICE_NAME}/target/${SERVICE_NAME}-*.jar /app/app.jar
USER app
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
