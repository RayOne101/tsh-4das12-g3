# Construction du jar
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B package -DskipTests

# Image d'exécution
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN adduser -S tsh
COPY --from=build /app/target/Colocation-*.jar app.jar
USER tsh
EXPOSE 8764
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
  CMD wget -qO- http://127.0.0.1:8764/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
