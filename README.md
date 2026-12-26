# OliveSmart Maroc

*Turning incomplete field signals into an explainable daily irrigation dose*

**EMSI Marrakech · SAI-7 · Topic 2.8**

[![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Cloud Gateway](https://img.shields.io/badge/Spring%20Cloud%20Gateway-2023.0-6DB33F?logo=spring&logoColor=white)](https://spring.io/projects/spring-cloud-gateway)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![React](https://img.shields.io/badge/React-18-61DAFB?logo=react&logoColor=black)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.5-3178C6?logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![Vite](https://img.shields.io/badge/Vite-5-646CFF?logo=vite&logoColor=white)](https://vitejs.dev/)
[![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-3-06B6D4?logo=tailwindcss&logoColor=white)](https://tailwindcss.com/)
[![FastAPI](https://img.shields.io/badge/FastAPI-0.115-009688?logo=fastapi&logoColor=white)](https://fastapi.tiangolo.com/)
[![scikit-learn](https://img.shields.io/badge/scikit--learn-1.10-F7931E?logo=scikitlearn&logoColor=white)](https://scikit-learn.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)](https://www.docker.com/)

---

## Overview

Moroccan olive growing consumes the bulk of its irrigation water during the summer peak, while
probe readings are sparse and local weather forecasts are unreliable. **OliveSmart** turns these
incomplete signals into an **actionable daily irrigation dose**, together with a confidence
interval and full traceability of the decision.

The scientific engine implements the research work
*"Water-Balance, Machine-Learning and Hybrid Models for Short-Term Olive Irrigation Dose
Recommendation: A Simulator-Based Comparison"*: **FAO-56 Penman-Monteith** water balance, a
**hybrid** model (FAO-56 + residual boosting on conformal quantiles), and a deterministic fallback
whenever inference is unavailable.

The system is deliberately **resilient by design**: no single dependency can make a recommendation
fail. A Python worker outage degrades the provenance (`prediction_source = FAO_FALLBACK`) without
interrupting the service.

## Why OliveSmart?

### Explainable decision
Every dose is the output of a named chain
(`SignalCollector → Predictor → DoseGuardRails → Recommendation`), not a black box.

### Graceful degradation
ML model, FAO-56 fallback, and an explicit block when the probe has been silent for more than
three days (a rule taken from the research report).

### Agronomic guard rails
Daily cap, significant rainfall, parcel quota, negligible-dose threshold, applied **in a
semantically meaningful order**.

### Multiple actors
Five spaces (Operator, Agronomist, Planner, Admin, ML Engine) filtered by the role carried in the
token, behind a single PWA.

### Centralised security
JWT RS256 validated exactly once at the gateway, identity propagated to internal services through
trusted headers; each service enforces its own authorisations with `@EnableMethodSecurity`.

### Minimal footprint
Nine containers only — no service registry, no orchestration platform: an MVP you can read, run
and understand with a single command.

### Targeted event bus
RabbitMQ carries exactly two audit business events, off the critical path: a decision or an
irrigation remains valid even with the broker down.

## Tech stack

![Java](https://img.shields.io/badge/Java_21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_3.3.5-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Spring Cloud Gateway](https://img.shields.io/badge/Spring_Cloud_Gateway-6DB33F?style=for-the-badge&logo=spring&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL_16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ_3.13-FF6600?style=for-the-badge&logo=rabbitmq&logoColor=white)
![React](https://img.shields.io/badge/React_18-61DAFB?style=for-the-badge&logo=react&logoColor=black)
![TypeScript](https://img.shields.io/badge/TypeScript_5.5-3178C6?style=for-the-badge&logo=typescript&logoColor=white)
![Vite](https://img.shields.io/badge/Vite_5-646CFF?style=for-the-badge&logo=vite&logoColor=white)
![Tailwind CSS](https://img.shields.io/badge/Tailwind_CSS_3-06B6D4?style=for-the-badge&logo=tailwindcss&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-009688?style=for-the-badge&logo=fastapi&logoColor=white)
![scikit-learn](https://img.shields.io/badge/scikit--learn_1.10-F7931E?style=for-the-badge&logo=scikitlearn&logoColor=white)
![Docker](https://img.shields.io/badge/Docker_Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)

Versions and the role of each brick: [Detailed tech stack](#detailed-tech-stack).

---

## Software architecture

A single entry point, five business services, and three infrastructure bricks serving the client
applications.

```
                        browser
                           │
                ┌──────────▼───────────┐
                │   web (nginx)   3000 │   React PWA
                └──────────┬───────────┘
                           │ /api
                ┌──────────▼───────────┐
                │  api-gateway    8080 │   JWT RS256, routing, X-User-*
                └──────────┬───────────┘
                           │
          ┌────────────────┼─────────────────┐
          │                │                 │
  ┌───────▼──────┐ ┌───────▼───────┐ ┌───────▼────────────┐
  │ auth         │ │ farm          │ │ irrigation         │
  │ 8082         │ │ 8083          │ │ 8089  (core)       │
  │ authdb       │ │ farmdb        │ │ irrigdb            │
  └──────────────┘ └───────┬───────┘ └───────┬────────────┘
                           │                 │ HTTP /v1/predict
                           │        ┌────────▼─────────────┐
                           │        │ ml-inference  8097   │
                           │        │ FastAPI + OLV-3      │
                           │        └──────────────────────┘
                           │                 │ AMQP (audit events)
                           │        ┌────────▼─────────────┐
                           │        │ rabbitmq      5672   │
                           │        │ console      15672   │
                           │        └──────────────────────┘
                   ┌───────▼───────────────────────────────┐
                   │ postgres : authdb · farmdb · irrigdb  │
                   └───────────────────────────────────────┘
```

Field measurements (weather observations, humidity probes, forecasts) were **absorbed into
`farm-service`**: they are the closest relative of the parcel and avoid two network hops on the
critical path of the recommendation.

| Module | Port | Role | Database |
|---|---|---|---|
| `auth-service` | 8082 | Accounts, roles, RS256 JWT issuance, JWKS | `authdb` |
| `farm-service` | 8083 | Farms, parcels, agronomic profile, assignments, **field measurements** | `farmdb` |
| `irrigation-service` | 8089 | **Scientific core**: recommendation, decision, water balance, guard rails | `irrigdb` |
| `ml-inference-service` | 8097 | FastAPI worker serving the OLV-3 artefacts | — (`bundle.pkl`) |
| `rabbitmq` | 5672 / 15672 | Event bus: publication and audit of irrigation decisions | — (`rabbitmq-data`) |
| `redis` | 6379 (internal) | Reserved (shared cache), not wired by the current code | — (`redis-data`) |
| `api-gateway` | 8080 | Entry point, routing, JWT validation | — |
| `web` | 3000 | React PWA (Operator / Agronomist / Planner / Admin / ML) | — |
| `postgres` | 5432 (internal) | Single instance hosting `authdb`, `farmdb`, `irrigdb` | — |

The user interface is entirely in French. The five spaces are **role-filtered views** of a single
PWA: there is no one front end per role, and no one microservice per role.

### Demo

> 🎥 **Demo video** — *[ insert the link to the demonstration video here ]*

A full walkthrough of the platform: signing in, creating a farm and a parcel, entering field
measurements, requesting a recommendation, validating it as an agronomist, declaring the actual
irrigation, and reading the traceability of the decision.

### Application roles

`EXPLOITANT`, `AGRONOME`, `PLANIFICATEUR`, `ML_ENGINEER`, `ADMIN`, plus the technical `SERVICE`
role reserved for inter-service calls.

**Shared libraries**

| Module | Content |
|---|---|
| `common-domain` | FAO-56 Penman-Monteith, `DoseGuardRails`, agronomic constants, soil textures |
| `common-web` | RFC 7807 error handling, `TraceIdFilter`, gateway authentication filter |
| `common-messaging` | Business events, RabbitMQ topology, failure-tolerant publishing |

The eleven out-of-scope modules (`alert`, `analytics`, `forecast`, `monitoring`, `notification`,
`prediction`, `report`, `sensor`, `weather`, `discovery-server`) were removed from the repository:
the MVP keeps only the nine containers described above.

### Event bus

OliveSmart remains mostly **synchronous**: the critical path (the operator asks for a dose, they
get it) never goes through the bus. RabbitMQ only carries two **audit events**, published *after*
the business transaction has been persisted.

```
irrigation-service ──publish──▶ olivesmart.events (topic)
                                     │
             irrigation.recommandation.validee ──▶ olivesmart.irrigation.decisions
             irrigation.recommandation.rejetee ──▶     (1 consumer)
             irrigation.application.declaree   ──▶ olivesmart.irrigation.applications
                                                       (1 consumer)
```

| Element | Value |
|---|---|
| Exchange | `olivesmart.events` (topic, durable) |
| Routing keys | `irrigation.recommandation.validee` · `irrigation.recommandation.rejetee` · `irrigation.application.declaree` |
| Queues | `olivesmart.irrigation.decisions` · `olivesmart.irrigation.applications` |
| Serialisation | JSON (`Jackson2JsonMessageConverter`) — never Java serialised |
| Console | <http://localhost:15672> (`olive` / `olive_dev_pwd`) |

**Design principle** — an unreachable broker must never make a use case fail.
`RabbitEventPublisher` catches `RuntimeException`, increments a failure counter and logs a warning;
the HTTP response stays `200`. This behaviour is covered by the test plan.

`switch` — `olivesmart.messaging.enabled=false` replaces the publisher with a no-op and registers
no queue. The service then starts without a broker, which protects isolated tests and offline runs.

---

## Table of contents

- [Overview](#overview)
- [Why OliveSmart?](#why-olivesmart)
- [Software architecture](#software-architecture)
  - [Demo](#demo)
  - [Event bus](#event-bus)
- [Features](#features)
- [Scientific engine](#scientific-engine)
  - [Machine learning study](#machine-learning-study)
- [Detailed tech stack](#detailed-tech-stack)
- [Project structure](#project-structure)
- [Docker configuration](#docker-configuration)
- [Getting started](#getting-started)
- [API](#api)
- [Demo walkthrough](#demo-walkthrough)
- [PWA front end](#pwa-front-end)
- [Tests](#tests)
- [Documents](#documents)
- [Contact](#contact)
- [Licence](#licence)

---

## Features

### Irrigation
- Per-parcel dose recommendation over a horizon (`1–14` days), with a confidence interval.
- FAO-56 Penman-Monteith water balance, ET₀ computed then converted into a net deficit.
- Provenance systematically recorded (`ML` or `FAO_FALLBACK`) together with the fallback cause.
- Mandatory agronomist decision (`VALIDEE` / `REJETEE`) before any irrigation declaration.
- Actual irrigation declaration (duration, flow rate) converted into volume and water depth.

### Field data
- Farms, parcels, agronomic profile (soil texture, growth stage, quota).
- Humidity probes with measurement freshness (`/freshness`) and blocking beyond 3 days.
- Daily weather observations and deterministic climatological forecasts for the Haouz.

### Platform
- Open sign-up limited to the `EXPLOITANT` role (protection against privilege escalation).
- Other roles assigned by an administrator.
- **RFC 7807** normalised errors (`application/problem+json`) with a stable business code.
- Installable PWA, working offline for the application shell.
- Chain health exposed: `/actuator/health` per service, `/api/v1/irrigation/model-status`.

---

## Scientific engine

```
SignalCollector  ──▶  Predictor  ──▶  DoseGuardRails  ──▶  Recommendation
 (resilient           (FAO-56         (cap, rainfall,      (persistence
  aggregation)         water           quota, threshold)    + event)
                       balance)
```

**1. Water balance** — `WaterBalancePredictor` computes the net deficit over the requested horizon
from ET₀ and effective rainfall:

```
ETc = Kc × ET₀          with Kc = 0.70 (doy 121–304, irrigation season) else 0.65
Pe  = 0.8 × P           if P > 5 mm, else 0
Deficit = Σ ETc − Σ Pe
```

**2. Guard rails** — `DoseGuardRails` applies four rules, **in a semantically meaningful order**:

| Order | Rule | Effect |
|---|---|---|
| 1 | Daily cap | dose ≤ 9 mm/day |
| 2 | Significant rainfall | if rainfall ≥ 15 mm → dose halved |
| 3 | Parcel quota | dose constrained to the quota (m³/ha) |
| 4 | Negligible dose | if dose < 2 mm → 0 (avoid marginal irrigation) |

The result is rounded to one decimal place.

**3. Confidence interval** — ±25 % by default, **doubled** when the signals are degraded.

**Verified ET₀ fixtures** (lat 31.63, doy/rH/u2/Rs given):

| Case | Expected ET₀ |
|---|---|
| doy 200, 28/38/19 °C, RH 45 %, u2 3.0, Rs 28 | **8.533441 mm** |
| doy 20 | **1.850970 mm** |
| doy 120 | **5.769417 mm** |
| doy 210 | **11.015229 mm** |

> The `0.77 × Rs` shortwave net radiation coefficient is **deliberately** kept as-is: it faithfully
> reproduces the original research notebook.

**ML extension** — `ml-inference-service` serves a **real trained model**. The hybrid engine
(FAO-56 + residual boosting, conformal quantiles) is produced by
`OLV3_NOTEBOOK_UNIQUE_v2_remarques_corrige.ipynb` and exposed by a FastAPI worker.
`irrigation-service` projects the 32 input features and calls this worker over REST; if it is
unreachable, it falls back to the local FAO-56 model: the system never goes down.

Details, HTTP contract, business rules and retraining procedure:
[docs/ML_INFERENCE.md](docs/ML_INFERENCE.md).

### Machine learning study

The pipeline compares several model families on the same seasonal test set (2022–2024 campaigns) in
order to measure the real contribution of machine learning compared with the water balance alone.
The target is the **required dose over 7 days (mm)**; the protocol is described in
[docs/ML_INFERENCE.md](docs/ML_INFERENCE.md).

| Model | Family | Role in the system |
|---|---|---|
| Naive climatology | Baseline | Lower bound — seasonal average, no signal |
| FAO-56 without probe (balance only) | Deterministic | Offline fallback |
| FAO-56 + probe (recalibration) | Deterministic | Offline fallback, probe available |
| Random Forest | Pure ML | Comparison |
| Gradient Boosting | Pure ML | Comparison |
| **Hybrid FAO-56 + residual boosting** | Hybrid | **Served by `ml-inference-service`** |

The metrics produced by the notebook for each model, each seed and each horizon (3, 7 and 14 days)
are: `MAE`, `RMSE`, `R²`, their variant restricted to the irrigation season, `Bias_season`, the
**risky under-irrigation** rate (`Under_irrig_%`, predicted dose more than `1.5 × horizon` below
the required dose) and the **average over-irrigation** (`Over_irrig_mm`).

The exact values per horizon are frozen inside the served bundle, not in this repository: they
depend on the seed and on the version of the weather dataset. To display them on your installation:

```bash
curl http://localhost:8080/api/v1/irrigation/model-status
```

The response exposes the model `version` (`olv3-1.0-seed42`), the retained hyperparameters, the
conformal bounds (`qLowMm`, `qHighMm`, `qSafetyMm`) and the metrics recorded at training time. A
gap between the API and the notebook larger than `0.5 mm` of seasonal RMSE signals artefact
desynchronisation.

---

## Detailed tech stack

#### Backend
| Technology | Usage |
|---|---|
| Java 21 (Temurin) | Language of the four services and the gateway |
| Spring Boot 3.3.5 | Application container, configuration, actuator |
| Spring Cloud Gateway 2023.0 | Routing, JWT validation, identity propagation |
| Spring Security + `@EnableMethodSecurity` | Authorisation by role and by method |
| Spring Data JPA + Hibernate 6 | Persistence |
| Flyway | Versioned migrations (`db/migration/`) |
| Maven 3.9 | Multi-module build |
| JJWT (RS256) | Token signing and validation |

#### Frontend
| Technology | Usage |
|---|---|
| React 18 + TypeScript 5.5 | User interface |
| Vite 5 | Development server and build |
| TanStack Query | API call caching and invalidation |
| Tailwind CSS 3 | Styling |
| `vite-plugin-pwa` | Manifest and service worker |

#### Data
| Technology | Usage |
|---|---|
| PostgreSQL 16 | Three logical databases in a single instance |
| RabbitMQ 3.13 | Audit event bus (`olivesmart.events`) |
| Docker Compose | Orchestration of the nine containers |

#### Machine learning
| Technology | Usage |
|---|---|
| FastAPI + Uvicorn | Inference worker (`services/ml-inference-service`) |
| scikit-learn 1.10 | Hybrid OLV-3 model (`bundle.pkl`) |
| NumPy / pandas | Projection of the 32 input features |

---

## Project structure

```
OliveSmart/
├── pom.xml                          # Parent POM (Spring Boot 3.3.5, Java 21)
├── common/
│   ├── common-domain/               # Pure agronomic science, no Spring
│   ├── common-web/                  # RFC 7807 errors, tracing, security
│   └── common-messaging/            # Events + RabbitMQ topology
├── infrastructure/
│   ├── api-gateway/                 # Spring Cloud Gateway
│   └── docker/                      # docker-compose + Dockerfile + init SQL
├── services/
│   ├── auth-service/                # accounts, roles, JWKS
│   ├── farm-service/                # farms, parcels, field measurements
│   ├── irrigation-service/          # ★ scientific core + ML client
│   └── ml-inference-service/        # FastAPI OLV-3 worker
├── scripts/
│   └── demo-seed.ps1                # full demonstration dataset
├── web/                             # React + Vite PWA
├── start.sh                         # build + start + health wait
└── docs/
    ├── architecture-olivesmart.png  # architecture diagram
    ├── PLAN.md                      # Detailed implementation plan
    └── ML_INFERENCE.md              # Python worker contract
```

Every service follows the same layered organisation:

```
ma.olivesmart.<service>/
├── api/              # REST controllers + DTOs
├── application/      # Use cases, orchestration
├── domain/           # Entities, aggregates, business rules
├── infrastructure/   # Persistence, adapters, messaging
└── config/           # Security, properties, beans
```

The `web/` front end follows its own responsibility-based split:

```
web/src/
├── api/              # HTTP client, types, endpoints
├── auth/             # JWT session, React context
├── components/       # Application shell, UI components
├── pages/            # Login, dashboard, account
└── spaces/           # Operator, Agronomist, Planner, Admin, ML
```

---

## Docker configuration

The whole platform — infrastructure, four Java applications, the ML worker and the PWA — starts
with a single command. Images are built locally: `infrastructure/docker/Dockerfile` compiles the
Maven modules (multi-stage JDK → JRE Alpine), and `web/Dockerfile` produces the Vite bundle served
by nginx.

### `infrastructure/docker/docker-compose.yml`

Excerpt of the application services; the full file also declares `postgres`, `farm-service`,
`ml-inference-service`, `rabbitmq`, `redis`, the `olivesmart` network and the `pg-data`,
`rabbitmq-data` and `redis-data` volumes.

```yaml
name: olivesmart

x-app: &app
  restart: unless-stopped
  networks:
    - olivesmart
  volumes:
    - ../common-config:/config:ro

services:

  postgres:
    image: postgres:16-alpine
    container_name: olivesmart-postgres
    environment:
      POSTGRES_USER: olive
      POSTGRES_PASSWORD: olive_dev_pwd
      POSTGRES_DB: postgres
    volumes:
      - pg-data:/var/lib/postgresql/data
      - ./init/core:/docker-entrypoint-initdb.d:ro   # creates authdb, farmdb, irrigdb
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U olive -d postgres"]

  auth-service:
    <<: *app
    build:
      context: ../..
      dockerfile: infrastructure/docker/Dockerfile
      args:
        MODULE: services/auth-service
    environment:
      SERVER_PORT: 8082
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/authdb
      SPRING_DATASOURCE_USERNAME: auth_svc
      SPRING_DATASOURCE_PASSWORD: auth_dev_pwd
    depends_on:
      postgres:
        condition: service_healthy

  irrigation-service:
    <<: *app
    build:
      context: ../..
      dockerfile: infrastructure/docker/Dockerfile
      args:
        MODULE: services/irrigation-service
    environment:
      SERVER_PORT: 8089
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/irrigdb
      SPRING_DATASOURCE_USERNAME: irrig_svc
      SPRING_DATASOURCE_PASSWORD: irrig_dev_pwd
      FARM_SERVICE_URL: http://farm-service:8083
      ML_INFERENCE_URL: http://ml-inference-service:8097
      ML_SERVICE_TOKEN: ${ML_SERVICE_TOKEN:-}
      RABBITMQ_HOST: rabbitmq
      RABBITMQ_PORT: 5672
      RABBITMQ_USERNAME: olive
      RABBITMQ_PASSWORD: olive_dev_pwd
    depends_on:
      rabbitmq:
        condition: service_healthy

  rabbitmq:
    image: rabbitmq:3.13-management-alpine
    container_name: olivesmart-rabbitmq
    <<: *app
    environment:
      RABBITMQ_DEFAULT_USER: olive
      RABBITMQ_DEFAULT_PASS: olive_dev_pwd
    ports:
      - "15672:15672"          # management console, 5672 stays internal
    volumes:
      - rabbitmq-data:/var/lib/rabbitmq
    healthcheck:
      test: ["CMD", "rabbitmq-diagnostics", "-q", "ping"]

  redis:
    image: redis:7-alpine
    container_name: olivesmart-redis
    <<: *app
    command: ["redis-server", "--appendonly", "yes"]
    volumes:
      - redis-data:/data
    healthcheck:
      test: ["CMD", "redis-cli", "ping"]

  api-gateway:
    <<: *app
    build:
      context: ../..
      dockerfile: infrastructure/docker/Dockerfile
      args:
        MODULE: infrastructure/api-gateway
    environment:
      SERVER_PORT: 8080
      OLIVESMART_GATEWAY_JWKS_URI: http://auth-service:8082/api/v1/auth/.well-known/jwks.json
      AUTH_SERVICE_URL: http://auth-service:8082
      FARM_SERVICE_URL: http://farm-service:8083
      IRRIGATION_SERVICE_URL: http://irrigation-service:8089
    ports:
      - "8080:8080"
    depends_on:
      redis:
        condition: service_healthy

  web:
    build:
      context: ../../web
      dockerfile: Dockerfile
    ports:
      - "3000:80"
```

### `infrastructure/docker/Dockerfile`

A single Dockerfile parameterised by `MODULE` builds the four Java applications and the gateway.

```dockerfile
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml .
COPY common/common-domain/pom.xml common/common-domain/pom.xml
COPY common/common-web/pom.xml common/common-web/pom.xml
COPY infrastructure/api-gateway/pom.xml infrastructure/api-gateway/pom.xml
COPY services/auth-service/pom.xml services/auth-service/pom.xml
COPY services/farm-service/pom.xml services/farm-service/pom.xml
COPY services/irrigation-service/pom.xml services/irrigation-service/pom.xml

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

ENV SPRING_PROFILES_ACTIVE=docker \
    SPRING_CONFIG_ADDITIONAL_LOCATION=optional:file:/config/ \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC"

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=6 \
    CMD curl -fsS http://localhost:${SERVER_PORT:-8080}/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
```

### What is automated

- **Databases and roles** — `infrastructure/docker/init/core/01-databases.sql` creates `authdb`,
  `farmdb`, `irrigdb` and their roles (`auth_svc`, `farm_svc`, `irrig_svc`) on the first start of
  the volume.
- **Datasources** — injected per service through `SPRING_DATASOURCE_URL` in the compose file.
- **Schemas** — Flyway migrates each database when the service starts.
- **Health** — healthchecks on `postgres`, `rabbitmq` and every application; the gateway and
  `irrigation-service` wait for their dependencies to be healthy.
- **Order** — postgres + rabbitmq → services → gateway → nginx.

### Network exposure

| Address | Content |
|---|---|
| <http://localhost:3000> | OliveSmart PWA (nginx, forwarding `/api` to the gateway) |
| <http://localhost:8080> | API Gateway (direct access, useful for `curl`) |
| <http://localhost:8080/actuator/health> | Gateway health |
| <http://localhost:15672> | RabbitMQ console (`olive` / `olive_dev_pwd`) |

`ml-inference-service` (8097), `postgres` (5432) and the AMQP port of `rabbitmq` (5672) publish
**no port** on the host: they are reachable only from the Compose network.

---

## Getting started

### Prerequisites

- **Docker** with Compose v2, and ~4 GB of free RAM
- **Git** to fetch the code
- A browser

JDK, Maven, Node.js and the Python libraries are installed **inside the Docker images**: nothing
else is required to run the platform.

### Installation

1. **Clone the repository**

   ```bash
   git clone https://github.com/aithalibi/OliveSmart.git
   cd OliveSmart
   ```

2. **Build and start**

   ```bash
   sh start.sh
   ```

The script generates a `.env` with random secrets, regenerates `models/bundle.pkl` if missing,
builds the images, waits for the nine containers to be healthy, then checks that the gateway
responds. The first run downloads the Maven dependencies and may take several minutes.

> **Windows.** `start.sh` runs under Git Bash or WSL. Otherwise, use the manual Docker sequence
> below.

```bash
cd OliveSmart/infrastructure/docker
docker compose up -d --build
```

If port 3000 is already taken: `PORT_APP=8090 sh start.sh`. To stop while keeping the data:
`sh start.sh --down`.

### Usage

1. **Open the application**

   - PWA: <http://localhost:3000>
   - API Gateway: <http://localhost:8080>
   - RabbitMQ console: <http://localhost:15672> (`olive` / `olive_dev_pwd`)

2. **Container status**

   ```bash
   cd infrastructure/docker
   docker compose ps
   ```

3. **Service logs**

   ```bash
   docker compose logs -f --tail 100 irrigation-service
   ```

4. **Rebuild a single service after a change**

   ```bash
   docker compose up -d --build irrigation-service
   ```

5. **Verify the end-to-end chain**

   ```bash
   powershell -ExecutionPolicy Bypass -File ./scripts/demo-seed.ps1
   ```

6. **Stop**

   ```bash
   docker compose down            # volumes are kept
   docker compose down -v         # start again from empty databases
   ```

### Demo accounts

`scripts/demo-seed.ps1` creates a multi-role account and a complete scenario. The following
accounts are available after running the script and/or the bootstrap:

| Role | E-mail address | Password |
|---|---|---|
| Administrator (all spaces) | `admin@olivesmart.ma` | value generated in `.env` |
| Operator | `exploitant@olivesmart.ma` | `Exploitant2026!` |
| Agronomist | `agronome@olivesmart.ma` | `Agronome2026!` |
| Demonstration (multi-role) | `demo.prof@olivesmart.ma` | `DemoOLIVE2026!` |

The `PLANIFICATEUR` and `ML_ENGINEER` roles are obtained by assigning the role from the
Administration space, or directly with `POST /api/v1/auth/users/{id}/roles`.

> **Warning** — the "Account roles" screen in the Administration space modifies the **currently
> signed-in** account. Removing `ADMIN` from that account closes your access to the administration.

> **Why does the administrator also carry `EXPLOITANT`?** `BootstrapAdmin` assigns the pair
> `{ADMIN, EXPLOITANT}`: administration is therefore usable from the very first start, even on an
> empty database, without having to self-register first. `ADMIN` is already part of the authorised
> roles of all five spaces, so this second role adds no rights: it only acts as a fallback. For
> this reason the interface displays "Administrator (all spaces)" instead of the raw role list.

> **The `.env` lives at the repository root, not in `infrastructure/docker`.** Compose only reads,
> by default, the `.env` placed next to the compose file: when running `docker compose` manually
> from `infrastructure/docker`, you must add `--env-file ../../.env`, otherwise
> `BOOTSTRAP_ADMIN_PASSWORD` arrives empty and no administrator is created. `start.sh` already
> handles this.

> **An existing administrator is never replaced.** If an `ADMIN` already exists in the database
> with a different password, `BootstrapAdmin` does nothing and `start.sh` prints "password:
> unknown". To start from a fresh account: `sh start.sh --down`, then
> `docker compose --env-file .env -f infrastructure/docker/docker-compose.yml down -v`, then
> `sh start.sh`.

### Java-only build

To compile and test outside Docker:

```bash
mvn clean install -DskipTests
```

Produces six modules: `common-domain`, `common-web`, `common-messaging`, `api-gateway`,
`auth-service`, `farm-service`, `irrigation-service`.

### Local run (outside containers)

There is neither Eureka nor a mandatory bus: the startup order does not matter. Start PostgreSQL
(`docker compose up -d postgres`), then in four terminals:

```bash
java -jar infrastructure/api-gateway/target/api-gateway-1.0.0.jar          # 8080
java -jar services/auth-service/target/auth-service-1.0.0.jar              # 8082
java -jar services/farm-service/target/farm-service-1.0.0.jar              # 8083
java -jar services/irrigation-service/target/irrigation-service-1.0.0.jar  # 8089
```

> **PostgreSQL port.** The `postgres` service in the Compose file publishes no port on the host: its
> default values (`localhost:5432`) are therefore only reachable once you expose the port yourself,
> for example by adding `ports: ["5432:5432"]` to the `postgres` service (or a local override file).
> On a machine where PostgreSQL is already running, override each datasource instead —
> `AUTH_DB_URL`, `FARM_DB_URL`, `IRRIG_DB_URL` — with the real host and port.

Then the front end:

```bash
cd web && npm install && npm run dev    # http://localhost:5173
```

The ML worker is started separately (see [docs/ML_INFERENCE.md](docs/ML_INFERENCE.md)); without it,
`irrigation-service` runs on the FAO-56 fallback.

### Initial administrator account

`BootstrapAdmin` creates an `ADMIN` account when `auth-service` starts, **only** if no administrator
exists yet and if a password has been provided. No default value ships with the code:

```bash
export BOOTSTRAP_ADMIN_EMAIL=admin@olivesmart.ma
export BOOTSTRAP_ADMIN_PASSWORD='<password of at least 10 characters>'
```

Without these variables, the service starts normally but creates no account. `start.sh` fills them
in automatically from the `.env` it generates, then checks the login and recreates `auth-service` if
needed. Open sign-ups (`POST /api/v1/auth/register`) can only carry the `EXPLOITANT` role; the other
roles are assigned afterwards by an administrator through `POST /api/v1/auth/users/{id}/roles`.

> **Tokens after a restart.** Without `olivesmart.auth.private-key-path`, `auth-service` generates
> an ephemeral RSA key pair on every start: already-issued tokens become invalid and `api-gateway`
> must be restarted too so it reloads the JWKS.

### ML model

`services/ml-inference-service/models/bundle.pkl` (36 MB) is **excluded from git** by `.gitignore`.
On a fresh clone, regenerate it before the first `docker compose up --build`:

```bash
cd services/ml-inference-service
python build_models.py
```

### Shutdown

```bash
docker compose down            # volumes are kept
docker compose down -v         # start again from empty databases
```

---

## API

All requests go through the gateway on **`http://localhost:8080`**.

### Authentication

```bash
# Sign-up: the role is always EXPLOITANT, any value sent is ignored
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"exploitant@olivesmart.ma","password":"Secret123!","fullName":"Yassine B."}'

# Login → { "accessToken": "...", "refreshToken": "..." }
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"exploitant@olivesmart.ma","password":"Secret123!"}'
```

### Recommendation

```bash
curl -X POST http://localhost:8080/api/v1/irrigation/recommendations \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"parcelId":"<uuid>","horizonDays":7}'
```

Response:

```json
{
  "id": "…",
  "parcelId": "…",
  "doseMm": 4.2,
  "doseM3Ha": 42.0,
  "intervalLowMm": 3.2,
  "intervalHighMm": 5.3,
  "horizonDays": 7,
  "status": "EN_ATTENTE_VALIDATION",
  "modelCode": "olv3-hybride-fao56",
  "modelVersion": "olv3-1.0-seed42",
  "predictionSource": "ML",
  "fallbackReason": null,
  "inputMeasuredAt": "2026-07-15T05:00:00Z",
  "issuedAt": "2026-07-15T06:00:00Z"
}
```

`predictionSource` is `ML` when the worker responded, `FAO_FALLBACK` otherwise — `fallbackReason`
then states the cause (worker unreachable, timeout, missing feature…).

> The `status` values are business enumerations stored in the database and exposed as-is by the
> API (`EN_ATTENTE_VALIDATION`, `VALIDEE`, `REJETEE`). They are not translated.

### Irrigation declaration

```bash
curl -X POST http://localhost:8080/api/v1/irrigation/applications \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"parcelId":"<uuid>","recommendationId":"<uuid>",
       "durationMin":180,"flowM3h":3.0,
       "appliedAt":"2026-07-16T05:00:00Z","note":""}'
```

The service computes `volumeM3` and `mmEquivalent`. The referenced recommendation must be in the
`VALIDEE` status, otherwise the API returns `422 RECOMMANDATION_STATUT_INVALIDE`.

### Provenance and model health

```bash
curl http://localhost:8080/api/v1/irrigation/model-status -H "Authorization: Bearer $TOKEN"
# { "workerReachable": true, "modelVersion": "olv3-1.0-seed42",
#   "featureCount": 32, "activeSource": "ML", "detail": "…" }
```

### Other endpoints

| Method | Path | Service |
|---|---|---|
| `GET` / `POST` | `/api/v1/auth/register`, `/api/v1/auth/login` | auth |
| `GET` | `/api/v1/auth/users/{id}` | auth |
| `POST` | `/api/v1/auth/users/{id}/roles` | auth (ADMIN) |
| `GET` | `/api/v1/auth/.well-known/jwks.json` | auth |
| `GET` / `POST` | `/api/v1/farms`, `/api/v1/parcels` | farm |
| `GET` / `POST` | `/api/v1/parcels/{id}/context` | farm |
| `POST` / `GET` | `/api/v1/sensors`, `/api/v1/sensors/parcels/{id}` | farm |
| `GET` | `/api/v1/sensors/parcels/{id}/freshness` | farm |
| `POST` / `GET` | `/api/v1/readings` | farm |
| `PUT` / `GET` | `/api/v1/weather/parcels/{id}/observations` | farm |
| `GET` | `/api/v1/forecasts/parcels/{id}` | farm |
| `GET` | `/api/v1/forecasts/parcels/{id}/rain-sum` | farm |
| `GET` / `POST` | `/api/v1/irrigation/recommendations` | irrigation |
| `POST` | `/api/v1/irrigation/recommendations/{id}/decision` | irrigation (AGRONOME/ADMIN) |
| `POST` | `/api/v1/irrigation/applications` | irrigation |
| `GET` | `/api/v1/irrigation/water-balance/**` | irrigation |
| `GET` | `/api/v1/irrigation/model-status` | irrigation |

Errors follow **RFC 7807** (`application/problem+json`) with a stable business `code`.

---

## Demo walkthrough

To recreate accounts holding every role plus a complete scenario (farm, parcel, probe,
measurements, recommendation):

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\demo-seed.ps1
```

Produced credentials: `demo.prof@olivesmart.ma` / `DemoOLIVE2026!`.

Complete loop, verified end to end:

| Step | Actor | Call |
|---|---|---|
| 1 | Operator | `POST /api/v1/farms` then `POST /api/v1/parcels` |
| 2 | Operator | `PUT /api/v1/weather/parcels/{id}/observations` — daily weather observation |
| 3 | Operator | `POST /api/v1/sensors` then `POST /api/v1/sensors/{sensorId}/readings` |
| 4 | Operator | `POST /api/v1/irrigation/recommendations` → status `EN_ATTENTE_VALIDATION` |
| 5 | Agronomist | `POST /api/v1/irrigation/recommendations/{id}/decision` → `VALIDEE` |
| 6 | Operator | `POST /api/v1/irrigation/applications` → volume and water depth computed |
| 7 | Everyone | `GET /api/v1/irrigation/recommendations/parcels/{id}` — history and provenance |

---

## PWA front end

React 18 + TypeScript + Vite + TanStack Query + Tailwind application, installable (manifest and
service worker generated by `vite-plugin-pwa`). It talks to the API exclusively through `/api`, so
the same image works behind nginx or in development.

```bash
cd web
npm install
npm run dev      # http://localhost:5173, proxy /api -> http://localhost:8080
npm run build    # tsc -b + vite build -> web/dist
```

> The development proxy is implemented in `web/vite-api-proxy.ts` (a custom `node:http` plugin)
> rather than through `server.proxy`: it neutralises the `host`, `connection` and `expect` headers,
> which desynchronise the stream on the Spring Cloud Gateway side.

Available spaces, filtered according to the role carried by the token:

| Space | Role | Features |
|---|---|---|
| Operator | `EXPLOITANT` | Create their farm and parcels, enter measurements, request a recommendation, declare the irrigation |
| Agronomist | `AGRONOME` | Validation queue, `VALIDEE` / `REJETEE` decision, traceability |
| Planner | `PLANIFICATEUR` | Water balance per parcel, campaign volumes |
| ML Engine | `ML_ENGINEER` | Worker status, model version, used features, active source |
| Administration | `ADMIN` | Platform farms, role assignment |

---

## Tests

```bash
mvn test                                        # everything
mvn -pl services/irrigation-service test        # a single module
```

Current unit test coverage (**82 tests**, all green):

| Module | Tests |
|---|---|
| `common-domain` | 34 |
| `common-web` | 1 |
| `common-messaging` | 5 |
| `auth-service` | 4 |
| `farm-service` | 10 |
| `irrigation-service` | 28 |

The front end is checked with `cd web; npm run build` (`tsc -b` under `noUnusedLocals` + `vite build`).

---

## Documents

| Document | Content | Location |
|---|---|---|
| Research report | *Water-Balance, Machine-Learning and Hybrid Models for Short-Term Olive Irrigation Dose Recommendation: A Simulator-Based Comparison* | to be placed in `docs/rapport/` |
| Training notebook | Features, hyperparameter tuning, per-horizon metrics, conformal quantiles | `services/ml-inference-service/` |
| ML worker contract | Inputs, outputs, business rules, retraining procedure | [docs/ML_INFERENCE.md](docs/ML_INFERENCE.md) |
| Implementation plan | Phase breakdown, acceptance criteria, non-regression tests | [docs/PLAN.md](docs/PLAN.md) |
| Architecture diagram | Client applications, API Gateway, five business services, Event Bus, PostgreSQL databases | [docs/architecture-olivesmart.png](docs/architecture-olivesmart.png) |
| Conception report | Full design document (French) | [docs/OliveSmart_Rapport_Conception.pdf](docs/OliveSmart_Rapport_Conception.pdf) |
| Application summary | Short functional summary (Darija) | [docs/OliveSmart_Resume_Application.pdf](docs/OliveSmart_Resume_Application.pdf) |

---

## Contributing

1. Create a branch from `main`: `git checkout -b feat/my-feature`.
2. Respect the layered split of each service and the semantics of the roles.
3. Add a test that fails without the change, then make it pass.
4. Verify `mvn test` (or the affected module) and `cd web; npm run build`.
5. Open a pull request describing the expected behaviour.

---

## Contact

**Repository** — <https://github.com/aithalibi/OliveSmart>
**Tracking** — open an *issue* on the repository for any bug or request.

**Team**

- Yasmine Ait Halibi ([@aithalibi](https://github.com/aithalibi))
- Chaima Qchiine
- Zakaria Ait Elhaj

**Supervision:** EMSI Marrakech — SAI-7 track.

---

## Licence

Academic project — research use.

---

**OliveSmart** — Turning incomplete field signals into an explainable daily irrigation dose
