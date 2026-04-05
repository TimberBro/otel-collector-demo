FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
COPY storage/pom.xml storage/pom.xml
COPY storage/src ./storage/src
COPY producer/pom.xml producer/pom.xml
COPY producer/src ./producer/src
COPY consumer/pom.xml consumer/pom.xml
COPY consumer/src ./consumer/src
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY api-gateway/src ./api-gateway/src
RUN mvn package -DskipTests

FROM eclipse-temurin:21-jre-alpine AS storage
WORKDIR /app
COPY --from=builder /app/storage/target/*.jar app.jar
RUN mkdir -p /otel
COPY opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

FROM eclipse-temurin:21-jre-alpine AS producer
WORKDIR /app
COPY --from=builder /app/producer/target/*.jar app.jar
RUN mkdir -p /otel
COPY opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

FROM eclipse-temurin:21-jre-alpine AS consumer
WORKDIR /app
COPY --from=builder /app/consumer/target/*.jar app.jar
RUN mkdir -p /otel
COPY opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

FROM eclipse-temurin:21-jre-alpine AS api-gateway
WORKDIR /app
COPY --from=builder /app/api-gateway/target/*.jar app.jar
RUN mkdir -p /otel
COPY opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
