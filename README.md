# Currency Conversion Service

A Spring Boot microservice that converts an amount from one currency to another. It gets the exchange rate from the companion **currency-exchange** service, multiplies it by the requested quantity, and returns the result.

The service is part of a Spring Cloud setup: it registers with a **Eureka** naming server, finds currency-exchange through Eureka, can read settings from a **Spring Cloud Config Server**, and sends traces to **Zipkin** through **RabbitMQ**. It can run directly with Maven or as a Docker container.

## Features

- **REST API for currency conversion**: give the source currency, target currency and quantity, and get back the converted amount.
- **Two ways to call the exchange service**:
  - `RestTemplate`: a plain HTTP call to a hard-coded `http://localhost:8000`.
  - **OpenFeign**: a declarative client (`CurrencyExchangeProxy`) that looks up `currency-exchange` in Eureka and load-balances across its instances.
- **Service discovery**: registers itself with Eureka as `currency-conversion`.
- **Centralized configuration**: optionally imports settings from a Config Server at `http://localhost:8888`. The service still starts if the Config Server is not running.
- **Distributed tracing**: Spring Cloud Sleuth adds trace and span IDs to the logs, samples every request (`probability=1.0`), and sends spans to Zipkin over RabbitMQ.
- **Actuator**: Spring Boot Actuator health endpoints.
- **Container image**: built with Spring Boot Buildpacks or with the multi-stage `Dockerfile`.

## Tech stack

| Component        | Version              |
|------------------|----------------------|
| Java             | 1.8 (source level)   |
| Spring Boot      | 2.6.6                |
| Spring Cloud     | 2021.0.1             |
| Build tool       | Maven (wrapper 3.8.4)|

## Architecture

```
                        Eureka naming server (:8761)
                          ▲                 ▲
                 register │                 │ register / lookup
                          │                 │
 client ──► currency-conversion (:8100) ──Feign──► currency-exchange (:8000)
                          │
                          ├─ config ──► Config Server (:8888, optional)
                          └─ traces ──► RabbitMQ (:5672) ──► Zipkin (:9411)
```

| Class                                   | Responsibility                                              |
|-----------------------------------------|-------------------------------------------------------------|
| `CurrencyConversionServiceApplication`  | Entry point; turns on Feign clients                         |
| `CurrencyCoversionController`           | REST endpoints                                              |
| `CurrencyExchangeProxy`                 | Feign client for `currency-exchange`, resolved via Eureka   |
| `CurrencyConversion`                    | Response model                                              |

## API

### Convert using Feign (recommended)

```
GET /currency-conversion-feign/from/{from}/to/{to}/quantity/{quantity}
```

The host of currency-exchange is looked up in Eureka, so this works wherever currency-exchange is registered, and it spreads calls across several instances.

### Convert using RestTemplate

```
GET /currency-conversion/from/{from}/to/{to}/quantity/{quantity}
```

This endpoint always calls `http://localhost:8000`, so it only works when currency-exchange runs on the same host. It does not work when the service runs in a Docker container.

### Example

```bash
curl http://localhost:8100/currency-conversion-feign/from/USD/to/INR/quantity/10
```

```json
{
  "id": 10001,
  "from": "USD",
  "to": "INR",
  "quantity": 10,
  "conversionMultiple": 65.00,
  "totalCalculatedAmount": 650.00,
  "environment": "8000"
}
```

| Field                   | Description                                                  |
|-------------------------|--------------------------------------------------------------|
| `id`                    | ID of the exchange record from currency-exchange             |
| `from` / `to`           | Currency codes                                               |
| `quantity`              | Amount to convert                                            |
| `conversionMultiple`    | Exchange rate returned by currency-exchange                  |
| `totalCalculatedAmount` | `quantity × conversionMultiple`                              |
| `environment`           | Host or instance information passed on from currency-exchange|

Example values are shown for illustration. The real values depend on the currency-exchange service.

### Actuator endpoints

| Endpoint             | Purpose         |
|----------------------|-----------------|
| `/actuator/health`   | Overall health  |

## Configuration

Settings in `src/main/resources/application.properties`:

| Property                               | Value                                     |
|----------------------------------------|-------------------------------------------|
| `spring.application.name`              | `currency-conversion`                     |
| `server.port`                          | `8100`                                    |
| `spring.config.import`                 | `optional:configserver:http://localhost:8888` |
| `eureka.client.serviceUrl.defaultZone` | `http://localhost:8761/eureka`            |
| `spring.sleuth.sampler.probability`    | `1.0`                                     |

Any of these can be overridden with an environment variable, using Spring Boot's relaxed binding. The ones you are most likely to change:

| Variable                               | Default                        | Description                         |
|----------------------------------------|--------------------------------|-------------------------------------|
| `EUREKA_CLIENT_SERVICEURL_DEFAULTZONE` | `http://localhost:8761/eureka` | Eureka naming server URL            |
| `SPRING_CONFIG_IMPORT`                 | `optional:configserver:http://localhost:8888` | Config Server location |
| `SPRING_RABBITMQ_HOST`                 | `localhost`                    | RabbitMQ host used to send traces   |
| `SPRING_ZIPKIN_SENDER_TYPE`            | `rabbit` (RabbitMQ is on the classpath) | How spans are sent to Zipkin |

## Getting started

### Prerequisites

- JDK 8 or later
- Docker (to build images and run the supporting services)
- A running **Eureka naming server** on port `8761`
- A running **currency-exchange** service registered with Eureka
- Optional: a **Spring Cloud Config Server** on port `8888`
- Optional, for tracing: **RabbitMQ** on port `5672` and **Zipkin** on port `9411`

To start RabbitMQ and Zipkin locally:

```bash
docker run -d --name rabbitmq -p 5672:5672 -p 15672:15672 rabbitmq:3-management
docker run -d --name zipkin -p 9411:9411 \
  -e RABBIT_URI=amqp://guest:guest@host.docker.internal:5672 \
  openzipkin/zipkin
```

Traces can then be viewed at http://localhost:9411.

### Run locally

```bash
./mvnw spring-boot:run
```

### Run tests

```bash
./mvnw test
```

The test loads the full application context, so expect connection errors in the log if Eureka, the Config Server or RabbitMQ are not running.

## Build a container image

**Option 1: Spring Boot Buildpacks**

```bash
./mvnw spring-boot:build-image
# produces currency/app-currency-conversion-service:0.0.1-SNAPSHOT
```

**Option 2: Dockerfile (multi-stage)**

The `Dockerfile` builds the JAR with Maven (`maven:3.6.1-jdk-8-alpine`) and runs it on `eclipse-temurin:17-jre`.

```bash
docker build -t currency/app-currency-conversion-service:0.0.1-SNAPSHOT .
```

The Dockerfile copies a JAR whose name includes the version (`currency-conversion-service-0.0.1-SNAPSHOT.jar`), so update it whenever the version in `pom.xml` changes.

### Run the container

Inside a container, `localhost` means the container itself, so point the service at the other services' hosts:

```bash
docker run -p 8100:8100 \
  -e EUREKA_CLIENT_SERVICEURL_DEFAULTZONE=http://host.docker.internal:8761/eureka \
  -e SPRING_CONFIG_IMPORT=optional:configserver:http://host.docker.internal:8888 \
  -e SPRING_RABBITMQ_HOST=host.docker.internal \
  currency/app-currency-conversion-service:0.0.1-SNAPSHOT
```

If all services run on one Docker network, use their container names instead of `host.docker.internal`.

## Useful commands

```bash
docker ps                                   # running containers
docker logs -f <container-id>               # follow the service logs
open http://localhost:8761                  # Eureka dashboard: check registrations
open http://localhost:9411                  # Zipkin UI: view traces
```
