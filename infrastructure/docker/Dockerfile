# Construction reproductible des services OliveSmart Maroc.
#
# Deux etapes : le contexte Maven est compile dans une image JDK complete, puis
# seul le JAR executable est copie dans une image JRE allegee.
#   docker build -f infrastructure/docker/Dockerfile --build-arg MODULE=services/farm-service .

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Le POM racine et les modules sont copies d'abord : la couche de resolution des
# dependances reste en cache tant que les POM ne changent pas.
COPY pom.xml .
COPY common/common-domain/pom.xml common/common-domain/pom.xml
COPY common/common-web/pom.xml common/common-web/pom.xml
COPY common/common-messaging/pom.xml common/common-messaging/pom.xml
COPY infrastructure/discovery-server/pom.xml infrastructure/discovery-server/pom.xml
COPY infrastructure/api-gateway/pom.xml infrastructure/api-gateway/pom.xml
COPY services/auth-service/pom.xml services/auth-service/pom.xml
COPY services/farm-service/pom.xml services/farm-service/pom.xml
COPY services/weather-service/pom.xml services/weather-service/pom.xml
COPY services/forecast-service/pom.xml services/forecast-service/pom.xml
COPY services/sensor-service/pom.xml services/sensor-service/pom.xml
COPY services/irrigation-service/pom.xml services/irrigation-service/pom.xml
COPY services/prediction-service/pom.xml services/prediction-service/pom.xml
COPY services/analytics-service/pom.xml services/analytics-service/pom.xml
COPY services/notification-service/pom.xml services/notification-service/pom.xml
COPY services/alert-service/pom.xml services/alert-service/pom.xml
COPY services/monitoring-service/pom.xml services/monitoring-service/pom.xml
COPY services/report-service/pom.xml services/report-service/pom.xml

RUN mvn -B -q -T1C dependency:go-offline -DskipTests || true

COPY common common
COPY infrastructure infrastructure
COPY services services

ARG MODULE
RUN mvn -B -T1C -pl ${MODULE} -am -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN apk add --no-cache curl && addgroup -S olive && adduser -S olive -G olive
USER olive

ARG MODULE
COPY --from=build /workspace/${MODULE}/target/*.jar /app/app.jar

# Profil commun (profil `docker`) monte par Docker Compose dans /config.
ENV SPRING_PROFILES_ACTIVE=docker \
    SPRING_CONFIG_ADDITIONAL_LOCATION=optional:file:/config/ \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC"

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=6 \
    CMD curl -fsS http://localhost:${SERVER_PORT:-8080}/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
