# Payment Gateway — SecurePay Core

This repository contains the SecurePay Core four-service payment platform imported from the project archive. The original payment-gateway starter project is retained in `legacy-payment-gateway/`.

## Repository layout

- `securepay-source/user-service` — public-facing user API
- `securepay-source/payment-service` — payment orchestration
- `securepay-source/ledger-service` — ledger and balance operations
- `securepay-source/notification-service` — notification handling
- `securepay-source/mysql` — MySQL initialization
- `securepay-source/docker-compose.yml` — local container orchestration
- `pom.xml` — root Maven reactor for all four services

## Prerequisites

- JDK 17 (JDK 21 can also be installed; use Java 17 for this project's build/runtime baseline)
- Maven 3.8+
- Docker Desktop with Docker Compose

Verify your tools:

```powershell
java -version
mvn -version
docker --version
docker compose version
```

## Build all services

Run from the repository root:

```powershell
mvn clean verify
```

The root Maven project aggregates the four independent Spring Boot service projects. Each service currently declares Spring Boot 3.1.6 and Java 17.

## Start the local Docker environment

Run from the repository root:

```powershell
docker compose -f securepay-source/docker-compose.yml up --build -d
docker compose -f securepay-source/docker-compose.yml ps
```

View logs:

```powershell
docker compose -f securepay-source/docker-compose.yml logs -f
```

Stop the stack:

```powershell
docker compose -f securepay-source/docker-compose.yml down
```

The Compose configuration publishes the user service on `localhost:8080` and MySQL on `localhost:3307`. The other application services are intended to remain internal to the Docker network.

## Important security and verification notes

This project is currently a development/demo baseline, not a production-ready payment platform. The imported Compose and application configuration contains development credentials and static internal secrets. Do not expose this stack publicly or reuse those values in production. Externalize credentials, rotate secrets, and review authentication/authorization before deployment.

The imported service projects do not currently contain tracked `src/test` test suites. A successful Maven build will therefore not establish transaction correctness, saga recovery correctness, idempotency, or security. Add unit, integration, and failure-path tests before treating the platform as validated.

See `securepay-source/README.md`, `securepay-source/SETUP_GUIDE.md`, and `securepay-source/API_REFERENCE.md` for the imported project documentation.
