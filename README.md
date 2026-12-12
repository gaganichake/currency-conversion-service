# Currency Conversion Service

A Spring Boot microservice that converts an amount from one currency to another. It gets the exchange rate from the companion **currency-exchange** service, multiplies it by the requested quantity, and returns the result.

The service is built to run on Kubernetes. Its configuration comes from environment variables, which can be supplied through a ConfigMap.

## Features

- **REST API for currency conversion**: give the source currency, target currency and quantity, and get back the converted amount.
- **Two ways to call the exchange service**:
  - `RestTemplate`: a plain HTTP call to a hard-coded `http://localhost:8000`.
  - **OpenFeign**: a declarative client (`CurrencyExchangeProxy`) whose host is set by the `CURRENCY_EXCHANGE_URI` environment variable.
- **Kubernetes-ready health probes**: Spring Boot Actuator liveness and readiness endpoints are turned on.
- **Distributed tracing**: Spring Cloud Sleuth adds trace and span IDs to the logs, and every request is sampled (`probability=1.0`).
- **Container image**: built with Spring Boot Buildpacks or with the multi-stage `Dockerfile`.
- **Kubernetes manifests**: `deployment.yaml` contains a Deployment, a LoadBalancer Service and a ConfigMap.

## Tech stack

| Component        | Version              |
|------------------|----------------------|
| Java             | 1.8 (source level)   |
| Spring Boot      | 2.6.6                |
| Spring Cloud     | 2021.0.1             |
| Build tool       | Maven (wrapper 3.8.4)|

## Architecture

```
 client ──► currency-conversion (:8100) ──► currency-exchange (:8000)
                      │
                      └─ host comes from the CURRENCY_EXCHANGE_URI env var
                         (default: http://localhost)
```

| Class                                   | Responsibility                                              |
|-----------------------------------------|-------------------------------------------------------------|
| `CurrencyConversionServiceApplication`  | Entry point; turns on Feign clients                         |
| `CurrencyCoversionController`           | REST endpoints                                              |
| `CurrencyExchangeProxy`                 | Feign client for `currency-exchange`                        |
| `CurrencyConversion`                    | Response model                                              |

## API

### Convert using Feign (recommended)

```
GET /currency-conversion-feign/from/{from}/to/{to}/quantity/{quantity}
```

### Convert using RestTemplate

```
GET /currency-conversion/from/{from}/to/{to}/quantity/{quantity}
```

This endpoint always calls `http://localhost:8000`, so it only works when currency-exchange runs on the same host. It does not work inside Kubernetes.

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
  "environment": "8000 v12"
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

| Endpoint                       | Purpose                  |
|--------------------------------|--------------------------|
| `/actuator/health`             | Overall health           |
| `/actuator/health/liveness`    | Kubernetes liveness      |
| `/actuator/health/readiness`   | Kubernetes readiness     |

## Configuration

Settings in `src/main/resources/application.properties`:

| Property                                     | Value                 |
|----------------------------------------------|-----------------------|
| `spring.application.name`                    | `currency-conversion` |
| `server.port`                                | `8100`                |
| `spring.sleuth.sampler.probability`          | `1.0`                 |
| `management.endpoint.health.probes.enabled`  | `true`                |

Environment variables:

| Variable                    | Default            | Description                                                             |
|-----------------------------|--------------------|-------------------------------------------------------------------------|
| `CURRENCY_EXCHANGE_URI`     | `http://localhost` | Scheme and host of currency-exchange. Feign adds the port `:8000` itself, so leave the port out. |

## Getting started

### Prerequisites

- JDK 8 or later
- Docker (to build images)
- A Kubernetes cluster and `kubectl` (to deploy)
- A running **currency-exchange** service on port `8000`

### Run locally

```bash
./mvnw spring-boot:run
```

To point it at a currency-exchange service on another host:

```bash
CURRENCY_EXCHANGE_URI=http://my-exchange-host ./mvnw spring-boot:run
```

### Run tests

```bash
./mvnw test
```

## Build a container image

**Option 1: Spring Boot Buildpacks**

```bash
./mvnw spring-boot:build-image
# produces currency/app-currency-conversion-service:0.0.12-SNAPSHOT
```

**Option 2: Dockerfile (multi-stage)**

```bash
docker build -t currency/app-currency-conversion-service:0.0.12-SNAPSHOT .
docker run -p 8100:8100 \
  -e CURRENCY_EXCHANGE_URI=http://host.docker.internal \
  currency/app-currency-conversion-service:0.0.12-SNAPSHOT
```

The Dockerfile copies a JAR whose name includes the version, so update it whenever the version in `pom.xml` changes.

## Deploy to Kubernetes

Deploy currency-exchange first, as a Service named `currency-exchange` on port `8000`. Then run:

```bash
kubectl apply -f deployment.yaml
kubectl get svc currency-conversion   # wait for EXTERNAL-IP
curl http://<EXTERNAL-IP>:8100/currency-conversion-feign/from/USD/to/INR/quantity/10
```

`deployment.yaml` creates these objects:

- **Deployment** `currency-conversion`: 1 replica, liveness and readiness probes on port `8100`, and environment variables loaded from the ConfigMap through `envFrom`.
- **Service** `currency-conversion`: type `LoadBalancer`, port `8100`.
- **ConfigMap** `currency-conversion`: sets `CURRENCY_EXCHANGE_URI=http://currency-exchange`.

### How the exchange host is configured

Kubernetes injects `<SERVICE>_SERVICE_HOST` variables only for Services that already exist when a pod starts. This service uses a custom variable from the ConfigMap instead, so the setting is present even if currency-exchange was down or created later.

To change the host:

```bash
kubectl edit configmap currency-conversion
kubectl rollout restart deployment currency-conversion
```

## Useful commands

```bash
kubectl get pods -l app=currency-conversion
kubectl logs -f deployment/currency-conversion
kubectl scale deployment currency-conversion --replicas=2
kubectl describe configmap currency-conversion
```
