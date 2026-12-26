FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src src
# Tests need a Docker daemon (Testcontainers), so they run outside the image build.
RUN mvn -q package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre
RUN useradd --system app
USER app
COPY --from=build /build/target/candidate-service.jar /app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app.jar"]
