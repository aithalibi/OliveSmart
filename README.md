# OliveSmart Maroc

**Turning incomplete field signals into an explainable daily irrigation dose**

*EMSI Marrakech - SAI-7 - Topic 2.8*

OliveSmart is a microservices platform that recommends a daily irrigation dose for olive groves. It fuses soil-probe readings, weather observations and forecasts - even when those signals are sparse or missing - into a single actionable dose, accompanied by a confidence interval and a complete audit trail of the decision. The scientific engine implements FAO-56 Penman-Monteith water balance combined with a hybrid machine-learning model, and degrades gracefully to a deterministic fallback whenever inference is unavailable.

## Table of Contents

- [Software Architecture](#software-architecture)
- [Docker Configuration](#docker-configuration)
- [Features](#features)
- [Technical Stack](#technical-stack)
- [Backend Project Structure](#backend-project-structure)
- [Getting Started](#getting-started)
- [Video Demonstration](#video-demonstration)
- [Contributors](#contributors)
- [Contact](#contact)
- [Contributing](#contributing)
- [Acknowledgments](#acknowledgments)

## Software Architecture

![OliveSmart Docker architecture: client applications, API Gateway, five business services, Event Bus and PostgreSQL databases](./docs/architecture-olivesmart.png)

The application uses a React PWA for the client interface, Spring Boot for the four Java microservices and the API gateway, and FastAPI for the machine-learning inference worker, with communication over RESTful APIs and JWT RS256 tokens validated once at the gateway. RabbitMQ carries exactly two audit events, off the critical path.

A single entry point, five business services, and three infrastructure bricks:

| Module | Port | Role | Database |
|---|---|---|---|
| `web` | 3000 | React PWA (Operator / Agronomist / Planner / Admin / ML) | - |
| `api-gateway` | 8080 | Entry point, routing, JWT validation | - |
| `auth-service` | 8082 | Accounts, roles, RS256 JWT issuance, JWKS | `authdb` |
| `farm-service` | 8083 | Farms, parcels, agronomic profile, assignments, field measurements | `farmdb` |
| `irrigation-service` | 8089 | Scientific core: recommendation, decision, water balance, guard rails | `irrigdb` |
| `ml-inference-service` | 8097 | FastAPI worker serving the OLV-3 artefacts | - (`bundle.pkl`) |
| `rabbitmq` | 5672 / 15672 | Event bus: publication and audit of irrigation decisions | - |
| `redis` | 6379 (internal) | Reserved (shared cache), not wired by the current code | - |
| `postgres` | 5432 (internal) | Single instance hosting `authdb`, `farmdb`, `irrigdb` | - |

Field measurements (weather observations, humidity probes, forecasts) were absorbed into `farm-service`: they are the closest relative of the parcel and avoid two network hops on the critical path.

**Application roles** - `EXPLOITANT`, `AGRONOME`, `PLANIFICATEUR`, `ML_ENGINEER`, `ADMIN`, plus the technical `SERVICE` role reserved for inter-service calls. The five spaces are role-filtered views of a single PWA: there is no one front end per role, and no one microservice per role.

## Docker Configuration

The project uses Docker to containerize the infrastructure, the four Java services, the ML worker and the PWA. Below are the detailed configurations for each part.

### Docker Compose Configuration

The full stack includes PostgreSQL, RabbitMQ, Redis, the four Java applications, the ML worker and the Nginx-served front end.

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

volumes:
  pg-data:
  rabbitmq-data:
  redis-data:

networks:
  olivesmart:
    driver: bridge
```

#### Backend Dockerfile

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

### Frontend Docker Configuration

The React frontend uses a multi-stage build process to create an optimised production image served by Nginx, which also proxies `/api` to the gateway.

#### Frontend Dockerfile

```dockerfile
# Stage 1: Build the React application
FROM node:20-alpine AS build

WORKDIR /app

# Copy package files
COPY package.json package-lock.json ./

# Install dependencies
RUN npm ci

# Copy source code
COPY . .

# Build the application
RUN npm run build

# Stage 2: Serve with Nginx
FROM nginx:1.25-alpine

# Copy built files to Nginx
COPY --from=build /app/dist /usr/share/nginx/html

# Copy the reverse-proxy configuration (/api -> api-gateway:8080)
COPY nginx.conf /etc/nginx/conf.d/default.conf

# Expose port 80
EXPOSE 80

# Start Nginx
CMD ["nginx", "-g", "daemon off;"]
```

### ML Worker Docker Configuration

The inference worker is a small FastAPI application bundled with the trained OLV-3 artefacts.

```dockerfile
FROM python:3.11-slim
WORKDIR /app

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY app ./app
COPY models ./models

EXPOSE 8097
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8097"]
```

### Running the Docker Containers

1. **Full platform (recommended):**
   ```bash
   # From the repository root
   sh start.sh
   ```
   The script generates a `.env` with random secrets, regenerates `models/bundle.pkl` if missing, builds the images, waits for the nine containers to be healthy, then checks that the gateway responds.

2. **Manual Docker Compose:**
   ```bash
   # Navigate to the compose directory
   cd infrastructure/docker
   # Build and start the containers
   docker compose up -d --build
   ```

3. **Access Points:**
   - Frontend Application (PWA): http://localhost:3000
   - API Gateway: http://localhost:8080
   - Gateway health: http://localhost:8080/actuator/health
   - RabbitMQ console: http://localhost:15672 (`olive` / `olive_dev_pwd`)

4. **Monitoring:**
   ```bash
   # View container logs
   docker compose logs -f --tail 100 irrigation-service

   # Check container status
   docker compose ps
   ```

5. **Stopping Services:**
   ```bash
   # Stop the stack, volumes are kept
   docker compose down

   # Stop and wipe the databases
   docker compose down -v
   ```

6. **Rebuilding a single service after a change:**
   ```bash
   docker compose up -d --build irrigation-service
   ```

`ml-inference-service` (8097), `postgres` (5432) and the AMQP port of `rabbitmq` (5672) publish **no port** on the host: they are reachable only from the Compose network.

### Environment Variables

Remember to set up your environment variables properly, especially for sensitive information like:
- Database credentials (`SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`)
- Bootstrap administrator (`BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD`)
- RabbitMQ credentials (`RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`)
- Inter-service token for the ML worker (`ML_SERVICE_TOKEN`)
- Gateway JWKS location (`OLIVESMART_GATEWAY_JWKS_URI`)

> **The `.env` lives at the repository root, not in `infrastructure/docker`.** Compose only reads, by default, the `.env` placed next to the compose file: when running `docker compose` manually from `infrastructure/docker`, add `--env-file ../../.env`, otherwise `BOOTSTRAP_ADMIN_PASSWORD` arrives empty and no administrator is created. `start.sh` already handles this.

### Production Considerations

1. **Frontend:**
   - Consider using environment variables for API endpoints
   - Implement proper caching headers in Nginx
   - Use a custom Nginx configuration for production

2. **Security:**
   - Never commit sensitive information in Dockerfiles
   - Use `.dockerignore` to exclude unnecessary files
   - Implement proper CORS settings
   - Use secure networks between containers
   - Provide `olivesmart.auth.private-key-path` so RSA keys survive restarts; otherwise every restart invalidates previously issued tokens

Note: The actual values shown in the compose files should be replaced with environment variables in a production setting.

## Features

### Irrigation
- **Dose Recommendation**: Per-parcel dose over a horizon of 1-14 days, with a confidence interval
- **FAO-56 Water Balance**: ET0 computed with Penman-Monteith, then converted into a net deficit
- **Systematic Provenance**: Every dose records `predictionSource` (`ML` or `FAO_FALLBACK`) with the fallback cause
- **Agronomist Validation**: Mandatory `VALIDEE` / `REJETEE` decision before any irrigation declaration
- **Irrigation Declaration**: Actual duration and flow rate converted into volume and water depth

### Field Data
- **Farms and Parcels**: Agronomic profile (soil texture, growth stage, quota) per parcel
- **Humidity Probes**: Measurement freshness exposed via `/freshness`, with blocking beyond 3 days
- **Weather**: Daily observations and deterministic climatological forecasts for the Haouz

### Scientific Engine
- **Explainable Chain**: `SignalCollector -> Predictor -> DoseGuardRails -> Recommendation`, never a black box
- **Four Guard Rails**: Daily cap of 9 mm/day, rainfall of 15 mm or more halves the dose, parcel quota, dose under 2 mm falls to 0
- **Confidence Interval**: +/- 25 % by default, doubled when the signals are degraded
- **Graceful Degradation**: A worker outage degrades provenance to `FAO_FALLBACK` without interrupting the service

### Platform
- **Open Sign-up**: Limited to the `EXPLOITANT` role, protecting against privilege escalation
- **Role Assignment**: Other roles granted by an administrator
- **RFC 7807 Errors**: Normalised `application/problem+json` responses with a stable business code
- **Installable PWA**: Offline-capable application shell
- **Health Monitoring**: `/actuator/health` per service, `/api/v1/irrigation/model-status` for the model

## Technical Stack

### Backend
- Java 21 (Temurin)
- Spring Boot 3.3.5
- Spring Cloud Gateway 2023.0
- Spring Security with `@EnableMethodSecurity`
- Spring Data JPA and Hibernate 6
- Flyway
- Maven 3.9+
- JJWT (RS256)

### Frontend
- React 18
- TypeScript 5.5
- Vite 5
- TanStack Query
- Tailwind CSS 3
- `vite-plugin-pwa`

### Data
- PostgreSQL 16
- RabbitMQ 3.13
- Redis 7
- Docker Compose

### Machine Learning
- Python 3.11
- FastAPI and Uvicorn
- scikit-learn 1.10
- NumPy and pandas

## Backend Project Structure

The backend code follows a modular and organised structure, leveraging Maven multi-module builds to share domain logic between services.

### 1. `common/common-domain`
- *Pure Agronomic Science:* FAO-56 Penman-Monteith implementation, `DoseGuardRails`, agronomic constants and soil textures
- Contains no Spring dependency, so it can be unit-tested in isolation
- Holds the 34 domain tests that pin the verified ET0 fixtures

### 2. `common/common-web`
- *Cross-cutting Web Concerns:* RFC 7807 error handling and `TraceIdFilter`
- Provides the gateway authentication filter that propagates identity to internal services
- Ensures every service returns the same error shape

### 3. `common/common-messaging`
- *Event Infrastructure:* Business events and RabbitMQ topology
- Provides a failure-tolerant publisher: an unreachable broker never fails a use case
- Can be disabled entirely with `olivesmart.messaging.enabled=false`

### 4. `infrastructure/api-gateway`
- *Edge Layer:* Spring Cloud Gateway routing and JWT RS256 validation
- Validates the token exactly once, then forwards `X-User-*` trusted headers
- Single public entry point for the whole platform

### 5. `services/auth-service`
- *Identity Layer:* Accounts, roles, RS256 JWT issuance and JWKS publication
- `BootstrapAdmin` creates the first administrator from environment variables only
- Open sign-up is hard-limited to the `EXPLOITANT` role

### 6. `services/farm-service`
- *Field Data Layer:* Farms, parcels, agronomic profiles, assignments, sensors, readings and weather
- Exposes measurement freshness so the irrigation service can detect stale probes
- The closest owner of the parcel aggregate

### 7. `services/irrigation-service`
- *Scientific Core:* The recommendation pipeline, decision workflow, water balance and guard rails
- Calls the ML worker over REST and falls back to FAO-56 when it is unreachable
- Publishes the two audit events after persisting the business transaction

### 8. `services/ml-inference-service`
- *Inference Layer:* FastAPI worker serving the trained OLV-3 artefacts
- Projects the 32 input features and returns the dose with its conformal bounds
- Times out after 900 ms so the caller can fall back quickly

### Additional Files and Directories:

#### Main Directories:
- **`infrastructure/docker/`**:
  - Contains `docker-compose.yml` and the parameterised `Dockerfile`
  - Houses `init/core/01-databases.sql`, which creates `authdb`, `farmdb`, `irrigdb` and their roles
  - Configures healthchecks and startup ordering

- **`services/*/src/main/java`**:
  - Contains all Java source code
  - Organised in logical packages per service
  - Each service follows the same five-layer split described above

- **`services/*/src/main/resources`**:
  - Contains `application.yml` per service
  - Stores the Flyway migrations under `db/migration/`
  - Includes logging configurations

- **`services/*/src/test`**:
  - Contains unit and integration tests
  - Mirrors the main source structure
  - Covers the 82 tests listed below

- **`web/`**:
  - The React PWA source
  - Split into `api/`, `auth/`, `components/`, `pages/` and `spaces/`

- **`docs/`**:
  - `architecture-olivesmart.png` - architecture diagram
  - `PLAN.md` - detailed implementation plan
  - `ML_INFERENCE.md` - Python worker contract

#### Configuration Files:
- **`pom.xml`**:
  - Maven parent configuration
  - Manages project dependencies and module list
  - Defines build configurations for all services

- **`start.sh`**:
  - Generates the `.env` with random secrets
  - Builds the images and waits for health
  - Verifies the gateway responds end to end

- **`infrastructure/docker/docker-compose.yml`**:
  - Defines the nine-container application
  - Configures service dependencies, networking and volumes

- **`.gitignore`**:
  - Excludes build outputs and local configuration
  - Prevents sensitive information from being committed

This structured organisation ensures:
- Clear separation of concerns
- Easy maintenance and scalability
- Efficient dependency management
- Streamlined development workflow
- Enhanced code reusability
- Simplified testing processes
- Secure application architecture

The modular approach allows for easy expansion and modification of features while maintaining code quality and system integrity.

### Dependencies

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-gateway</artifactId>
</dependency>
<dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <scope>runtime</scope>
</dependency>
<dependency>
    <groupId>org.flywaydb</groupId>
    <artifactId>flyway-database-postgresql</artifactId>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-impl</artifactId>
    <version>0.12.6</version>
    <scope>runtime</scope>
</dependency>
<!-- Other dependencies are in the root pom.xml -->
```

## Getting Started

Here are step-by-step instructions to set up and run OliveSmart locally.

### Prerequisites:

1. **Git:**
   - Ensure you have Git installed. If not, download and install it from [git-scm.com](https://git-scm.com/).

2. **Docker:**
   - Install Docker with Compose v2.
   - Provide 4 GB or more of free RAM.

3. **JDK 21** *(only for the Java-only build)*:
   - Install Java Development Kit 21.
   - Configure the `JAVA_HOME` environment variable.

4. **Node.js** *(only for local front-end development)*:
   - Install Node.js (LTS version) from [nodejs.org](https://nodejs.org/).

5. **Python 3.11** *(only to regenerate the ML bundle)*:
   - Needed only once if `models/bundle.pkl` is missing.

JDK, Maven, Node.js and the Python libraries are installed **inside the Docker images**: nothing else is required to run the platform.

### Backend Setup:

1. **Clone the Project:**
   - Clone the repository by running the following command:
     ```bash
     git clone https://github.com/aithalibi/OliveSmart.git
     cd OliveSmart
     ```

2. **Generate the ML bundle (first run only):**
   - `models/bundle.pkl` (36 MB) is excluded from Git:
     ```bash
     cd services/ml-inference-service
     python build_models.py
     ```

3. **Build and start the stack:**
   ```bash
   sh start.sh
   ```
   - On Windows, `start.sh` runs under Git Bash or WSL. Otherwise use the manual Docker sequence:
     ```bash
     cd infrastructure/docker
     docker compose up -d --build
     ```
   - If port 3000 is already taken: `PORT_APP=8090 sh start.sh`.

4. **Verify the backend:**
   - Gateway health: [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health)
   - It should report `{"status":"UP"}` once all dependencies are healthy.

5. **Java-only build and tests:**
   ```bash
   mvn clean install -DskipTests
   mvn test                                        # 82 tests
   mvn -pl services/irrigation-service test        # a single module
   ```

### Web Interface Setup:

1. **Install Dependencies:**
   - Navigate to the `web` directory:
     ```bash
     cd web
     ```
   - Install the necessary dependencies by running:
     ```bash
     npm install
     ```

2. **Run Frontend:**
   - Start the development server by running:
     ```bash
     npm run dev
     ```

3. **Access the Web Interface:**
   - Open your browser and navigate to [http://localhost:5173](http://localhost:5173) to access the PWA.
   - The dev server proxies `/api` to `http://localhost:8080` through `web/vite-api-proxy.ts`.

### Docker Setup:

1. **Build and Run with Docker:**
   ```bash
   cd infrastructure/docker
   docker compose up -d --build
   ```

2. **Verify Services:**
   - Web PWA: [http://localhost:3000](http://localhost:3000)
   - API Gateway: [http://localhost:8080](http://localhost:8080)
   - RabbitMQ console: [http://localhost:15672](http://localhost:15672)

### Demo Accounts

`scripts/demo-seed.ps1` creates a multi-role account and a complete scenario (farm, parcel, probe, measurements, recommendation).

| Role | E-mail address | Password |
|---|---|---|
| Administrator (all spaces) | `admin@olivesmart.ma` | value generated in `.env` |
| Operator | `exploitant@olivesmart.ma` | `Exploitant2026!` |
| Agronomist | `agronome@olivesmart.ma` | `Agronome2026!` |
| Demonstration (multi-role) | `demo.prof@olivesmart.ma` | `DemoOLIVE2026!` |

Run the seed script with:
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\demo-seed.ps1
```

## Video Demonstration


> *[ insert the link to the demonstration video here ]*


A full walkthrough of the platform: signing in, creating a farm and a parcel, entering field measurements, requesting a recommendation, validating it as an agronomist, declaring the actual irrigation, and reading the traceability of the decision.

## Contributors
- Yasmine Ait Halibi ([@aithalibi](https://github.com/aithalibi))
- Chaima Qchiine
- Zakaria Ait Elhaj

**Supervision:** EMSI Marrakech - SAI-7 track.

## Contact
For any questions, feedback, or support, feel free to reach out:

- **Repository**: [github.com/aithalibi/OliveSmart](https://github.com/aithalibi/OliveSmart)
- **Issues**: open an issue on the repository for any bug or request
- **Team**:
  - Yasmine Ait Halibi - [@aithalibi](https://github.com/aithalibi)
  - Chaima Qchiine
  - Zakaria Ait Elhaj

## Contributing

We welcome contributions! Please follow these steps:

1. Fork the repository
2. Create a feature branch from `main` (`git checkout -b feat/my-feature`)
3. Respect the layered split of each service and the semantics of the roles
4. Add a test that fails without the change, then make it pass
5. Verify `mvn test` and `cd web; npm run build`
6. Commit your changes
7. Push to the branch
8. Submit a pull request describing the expected behaviour

## Acknowledgments

- The authors of *Water-Balance, Machine-Learning and Hybrid Models for Short-Term Olive Irrigation Dose Recommendation: A Simulator-Based Comparison*, whose protocol the scientific engine implements
- FAO Irrigation and Drainage Paper 56 (Penman-Monteith reference evapotranspiration)
- All contributors and testers of the OliveSmart project
