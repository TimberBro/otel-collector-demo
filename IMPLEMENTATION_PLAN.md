# Implementation Plan

## Overview

PoC of a distributed observability stack. Four Java Spring Boot services communicate via REST and Kafka, all instrumented with OpenTelemetry. Traces, metrics, and logs flow through the OTel Collector into Tempo, Prometheus, and Loki respectively, visualized in Grafana.

---

## Architecture

### Request Flow

```
Client --> api-gateway:8080 --> producer:8081 --> Kafka --> consumer:8082 --> storage:8083 --> PostgreSQL
Client <-- api-gateway:8080 <-- storage:8083 (GET reads)
```

### Observability Flow

```
All services (OTel Java Agent)
  |-- traces  --> OTel Collector --> Tempo
  |-- metrics --> OTel Collector --> Prometheus
  +-- logs    --> OTel Collector --> Loki
Grafana <--- queries all three
```

### Tech Stack

| Layer          | Choice                                  |
|----------------|-----------------------------------------|
| Java           | 21                                      |
| Spring Boot    | 3.4.x                                   |
| Build          | Maven multi-module                      |
| DB             | PostgreSQL + JPA `ddl-auto=update`      |
| Messaging      | Kafka                                   |
| Orchestration  | Docker Compose                          |
| Tracing        | OTel Java Agent --> Collector --> Tempo |
| Metrics        | OTel Java Agent --> Collector --> Prometheus |
| Logs           | OTel Java Agent --> Collector --> Loki  |
| Dashboards     | Grafana (auto-provisioned datasources)  |

---

## Domain Model

### Entity: Order

| Field       | Type              | Description           |
|-------------|-------------------|-----------------------|
| id          | UUID              | Primary key           |
| product     | String            | Product name          |
| quantity    | int               | Ordered quantity      |
| status      | enum              | CREATED, PROCESSING, COMPLETED |
| createdAt   | Instant           | Timestamp             |

### DTO (duplicated in each service, no shared module)

`OrderDto` — `id`, `product`, `quantity`, `status`, `createdAt`

---

## Service Responsibilities

| Service      | Port | Dependencies       | Role                                                                                      |
|--------------|------|--------------------|-------------------------------------------------------------------------------------------|
| api-gateway  | 8080 | producer, storage  | REST entrypoint. `POST /orders` forwards to producer. `GET /orders/{id}` queries storage  |
| producer     | 8081 | Kafka              | Receives from gateway, publishes `OrderCreatedEvent` to Kafka `orders` topic              |
| consumer     | 8082 | Kafka, storage     | Listens on `orders` topic, calls storage to persist order                                 |
| storage      | 8083 | PostgreSQL         | Spring Data JPA CRUD + REST API. Manages Order entity                                     |

---

## Project Structure

```
metrics-demo/
├── docker-compose.yml
├── .env
├── IMPLEMENTATION_PLAN.md
├── README.md
├── prometheus/
│   └── prometheus.yml
├── grafana/
│   └── provisioning/
│       └── datasources/
│           └── datasources.yml
├── loki/
│   └── loki-config.yml
├── tempo/
│   └── tempo-local.yml
├── otel-collector/
│   └── otel-config.yml
└── services/
    ├── pom.xml
    ├── api-gateway/
    │   ├── pom.xml
    │   ├── Dockerfile
    │   ├── src/main/java/demo/apigateway/
    │   │   ├── ApiGatewayApplication.java
    │   │   ├── OrderController.java
    │   │   └── config/RestClientConfig.java
    │   └── src/main/resources/
    │       └── application.yml
    ├── producer/
    │   ├── pom.xml
    │   ├── Dockerfile
    │   ├── src/main/java/demo/producer/
    │   │   ├── ProducerApplication.java
    │   │   ├── ProducerController.java
    │   │   └── OrderProducer.java
    │   └── src/main/resources/
    │       └── application.yml
    ├── consumer/
    │   ├── pom.xml
    │   ├── Dockerfile
    │   ├── src/main/java/demo/consumer/
    │   │   ├── ConsumerApplication.java
    │   │   └── OrderConsumer.java
    │   └── src/main/resources/
    │       └── application.yml
    └── storage/
        ├── pom.xml
        ├── Dockerfile
        ├── src/main/java/demo/storage/
        │   ├── StorageApplication.java
        │   ├── entity/Order.java
        │   ├── repository/OrderRepository.java
        │   ├── service/OrderService.java
        │   └── OrderController.java
        └── src/main/resources/
            └── application.yml
```

---

## Implementation Steps

### Step 1: Infra Configuration Files

#### 1.1 prometheus/prometheus.yml
- Scrape config targeting OTel Collector at `otel-collector:8889` for Prometheus exporter
- Scrape Spring Boot actuator endpoints for each service (api-gateway:8080, producer:8081, consumer:8082, storage:8083) at `/actuator/prometheus`
- Evaluation interval: 15s

#### 1.2 loki/loki-config.yml
- Single binary mode
- Ingestion via OTel Collector (not directly)
- Storage: filesystem (boltdb-shipper)
- Schema: v12
- Limits: reasonable defaults for PoC

#### 1.3 tempo/tempo-local.yml
- Single binary mode
- Receives traces via OTel Collector (otlp receiver in collector, otlp exporter to tempo)
- Storage: local filesystem
- Trace retention: 24h

#### 1.4 otel-collector/otel-config.yml
- **Receivers:**
  - `otlp` (gRPC on :4317) — traces, metrics, logs from Java agents
- **Processors:**
  - `memory_limiter` — 64MiB, 128MiB hard limit
  - `batch` — 5s timeout, 1024 items
- **Exporters:**
  - `prometheus` (endpoint :8889) — Prometheus scrapes from here
  - `otlp` (tempo:4317) — forwards traces to Tempo
  - `loki` (loki:3100) — forwards logs to Loki
- **Service pipelines:**
  - traces: otlp -> memory_limiter -> batch -> otlp(tempo)
  - metrics: otlp -> memory_limiter -> batch -> prometheus
  - logs: otlp -> memory_limiter -> batch -> loki

#### 1.5 grafana/provisioning/datasources/datasources.yml
- Prometheus: `http://prometheus:9090`
- Tempo: `http://tempo:3200` (with derived fields for traceID from logs)
- Loki: `http://loki:3100` (with derived fields for traceID linking to Tempo)

### Step 2: Docker Compose

#### 2.1 docker-compose.yml

**Network:** single bridge network `observability`

**Infrastructure services:**
- `zookeeper` — image `confluentinc/cp-zookeeper:7.7.0`, port 2181
- `kafka` — image `confluentinc/cp-kafka:7.7.0`, port 9092, depends on zookeeper
- `postgres` — image `postgres:16-alpine`, port 5432, env: POSTGRES_DB=orders, POSTGRES_USER=postgres, POSTGRES_PASSWORD=postgres, volume for data persistence
- `prometheus` — image `prom/prometheus:v2.54.1`, port 9090, mount prometheus.yml
- `loki` — image `grafana/loki:2.9.10`, port 3100, mount loki-config.yml
- `tempo` — image `grafana/tempo:2.5.0`, port 3200, mount tempo-local.yml
- `otel-collector` — image `otel/opentelemetry-collector-contrib:0.102.1`, ports 4317, 8889, mount otel-config.yml
- `grafana` — image `grafana/grafana:10.4.2`, port 3000, mount datasources provisioning

**Application services (built from Dockerfiles):**
- `api-gateway` — build `./services/api-gateway`, port 8080, env: OTEL_SERVICE_NAME=api-gateway, KAFKA_BOOTSTRAP_SERVERS=kafka:9092, depends_on: producer, storage, kafka
- `producer` — build `./services/producer`, port 8081, env: OTEL_SERVICE_NAME=producer, KAFKA_BOOTSTRAP_SERVERS=kafka:9092, depends_on: kafka
- `consumer` — build `./services/consumer`, port 8082, env: OTEL_SERVICE_NAME=consumer, KAFKA_BOOTSTRAP_SERVERS=kafka:9092, depends_on: kafka, storage
- `storage` — build `./services/storage`, port 8083, env: OTEL_SERVICE_NAME=storage, SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/orders, depends_on: postgres

**Common Java service env vars:**
```
JAVA_TOOL_OPTIONS=-javaagent:/otel/opentelemetry-javaagent.jar
OTEL_EXPORTER_OTLP_ENDPOINT=http://otel-collector:4317
OTEL_METRICS_EXPORTER=otlp
OTEL_LOGS_EXPORTER=otlp
```

#### 2.2 .env
- COMPOSE_PROJECT_NAME=metrics-demo
- OTEL_JAVA_AGENT_VERSION=2.7.0

### Step 3: Parent POM

#### services/pom.xml
- Parent: `org.springframework.boot:spring-boot-starter-parent:3.4.2`
- Group: `demo`, artifact: `services`, packaging: `pom`
- Modules: api-gateway, producer, consumer, storage
- Java 21
- Properties: spring-boot.version, otel-agent.version
- Dependency management:
  - `spring-kafka`
  - `spring-boot-starter-data-jpa`
  - `postgresql`
  - `spring-boot-starter-web`
  - `spring-boot-starter-actuator`
  - `io.micrometer:micrometer-tracing-bridge-otel`
  - `io.opentelemetry:opentelemetry-exporter-otlp`
  - `io.github.openfeign:feign-core` (optional, may use RestTemplate instead)

### Step 4: Storage Service

#### 4.1 pom.xml
- Dependencies: spring-boot-starter-web, spring-boot-starter-data-jpa, postgresql, spring-boot-starter-actuator, micrometer-tracing-bridge-otel, opentelemetry-exporter-otlp

#### 4.2 application.yml
- server.port: 8083
- spring.datasource.url: jdbc:postgresql://localhost:5432/orders
- spring.datasource.username: postgres
- spring.datasource.password: postgres
- spring.jpa.hibernate.ddl-auto: update
- spring.jpa.show-sql: false
- management.endpoints.web.exposure.include: health,info,prometheus,metrics

#### 4.3 Entity: Order.java
- `@Entity`, `@Table(name="orders")`
- `@Id` UUID with `@GeneratedValue(strategy = AUTO)`
- Fields: product (String), quantity (int), status (OrderStatus enum), createdAt (Instant)
- All-args constructor, no-args constructor, getters/setters

#### 4.4 Enum: OrderStatus.java
- `CREATED`, `PROCESSING`, `COMPLETED`

#### 4.5 Repository: OrderRepository.java
- Extends `JpaRepository<Order, UUID>`

#### 4.6 Service: OrderService.java
- `@Service`
- `createOrder(OrderDto)` — maps DTO to entity, saves, returns DTO
- `getOrder(UUID id)` — finds by id, maps to DTO
- `getAllOrders()` — returns list of DTOs
- `updateStatus(UUID id, OrderStatus status)` — updates order status

#### 4.7 Controller: OrderController.java
- `@RestController`, `@RequestMapping("/api/orders")`
- `POST /` — create order (body: OrderDto without id/status)
- `GET /{id}` — get order by id
- `GET /` — list all orders
- `PATCH /{id}/status` — update order status

#### 4.8 Dockerfile
- Stage 1 (builder): maven:3.9-eclipse-temurin-21, copy pom + src, `mvn package -DskipTests`
- Stage 2 (runtime): eclipse-temurin:21-jre-alpine, copy JAR from builder, download OTel agent, expose 8080

### Step 5: Producer Service

#### 5.1 pom.xml
- Dependencies: spring-boot-starter-web, spring-kafka, spring-boot-starter-actuator, micrometer-tracing-bridge-otel, opentelemetry-exporter-otlp

#### 5.2 application.yml
- server.port: 8081
- spring.kafka.bootstrap-servers: localhost:9092
- spring.kafka.producer.key-serializer: org.apache.kafka.common.serialization.StringSerializer
- spring.kafka.producer.value-serializer: org.springframework.kafka.support.serializer.JsonSerializer
- management.endpoints.web.exposure.include: health,info,prometheus,metrics

#### 5.3 ProducerController.java
- `@RestController`, `@RequestMapping("/api/orders")`
- `POST /` — accepts OrderDto, delegates to OrderProducer

#### 5.4 OrderProducer.java
- `@Service`
- Injected `KafkaTemplate<String, OrderDto>`
- `sendOrder(OrderDto)` — publishes to topic `orders` with key = orderId

### Step 6: Consumer Service

#### 6.1 pom.xml
- Dependencies: spring-boot-starter-web, spring-kafka, spring-boot-starter-actuator, micrometer-tracing-bridge-otel, opentelemetry-exporter-otlp

#### 6.2 application.yml
- server.port: 8082
- spring.kafka.bootstrap-servers: localhost:9092
- spring.kafka.consumer.group-id: order-consumer-group
- spring.kafka.consumer.auto-offset-reset: earliest
- spring.kafka.consumer.key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
- spring.kafka.consumer.value-deserializer: org.springframework.kafka.support.serializer.JsonDeserializer
- spring.kafka.consumer.properties.spring.json.trusted.packages: "*"
- storage.service.url: http://storage:8083
- management.endpoints.web.exposure.include: health,info,prometheus,metrics

#### 6.3 OrderConsumer.java
- `@Service`
- `@KafkaListener(topics = "orders", groupId = "order-consumer-group")`
- On message: call storage service `POST /api/orders` to persist, then `PATCH /api/orders/{id}/status` to set PROCESSING

### Step 7: API Gateway Service

#### 7.1 pom.xml
- Dependencies: spring-boot-starter-web, spring-boot-starter-actuator, micrometer-tracing-bridge-otel, opentelemetry-exporter-otlp

#### 7.2 application.yml
- server.port: 8080
- producer.service.url: http://producer:8081
- storage.service.url: http://storage:8083
- management.endpoints.web.exposure.include: health,info,prometheus,metrics

#### 7.3 RestClientConfig.java
- `@Configuration`
- Beans for `RestTemplate` to producer and storage services
- Interceptor to propagate trace context headers (W3C traceparent)

#### 7.4 OrderController.java
- `@RestController`, `@RequestMapping("/api/orders")`
- `POST /` — forwards to producer service, returns response
- `GET /{id}` — queries storage service, returns response
- `GET /` — queries storage service for all orders, returns response

### Step 8: Dockerfiles (All Services)

Common pattern for all 4 services:
```dockerfile
# Build stage
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn package -DskipTests

# Runtime stage
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar
RUN wget -q https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v2.7.0/opentelemetry-javaagent.jar -O /otel/opentelemetry-javaagent.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### Step 9: README Update

Update README.md with:
- Updated architecture diagram
- Prerequisites (Docker, Docker Compose)
- Quick start: `docker compose up --build`
- Service endpoints table
- Grafana URL: http://localhost:3000 (admin/admin)
- Example curl commands to test the flow

---

## Verification

After `docker compose up --build`:

1. **Health check:** `curl http://localhost:8080/actuator/health` on each service
2. **Create order:** `curl -X POST http://localhost:8080/api/orders -H "Content-Type: application/json" -d '{"product":"widget","quantity":5}'`
3. **Get order:** `curl http://localhost:8080/api/orders/{id}`
4. **Grafana:** Open http://localhost:3000
   - Explore -> Tempo -> search traces
   - Explore -> Prometheus -> query `http_server_requests_seconds_count`
   - Explore -> Loki -> query `{service_name="api-gateway"}`
5. **Trace propagation:** Verify trace spans across all 4 services in Tempo
