# PayLink

[![CI](https://github.com/MrQuartz99/PayLink/actions/workflows/ci.yml/badge.svg)](https://github.com/MrQuartz99/PayLink/actions/workflows/ci.yml)

A bill-payment and digital-wallet backend: customers pay utility bills (electricity, water, mobile
top-up, internet) from a wallet, through billers with very different APIs, without ever being charged
twice or losing money when a biller is slow, down or answers late.

> Year-work project. The team workflow, rules and definition of done are in **[AGENTS.md](AGENTS.md)**.
> Read it before your first commit.

## Screenshots

| Sign in (demo roles) | Review: bill, fee and total before paying |
|---|---|
| ![Sign-in page with demo role buttons](docs/screenshots/sign-in.jpg) | ![Review step showing bill amount, service fee and total](docs/screenshots/customer-pay-review.jpg) |
| **Agent pay on behalf of a customer** | **Admin dashboard** |
| ![Agent pay with customer lookup and payment summary](docs/screenshots/agent-pay.jpg) | ![Admin dashboard with daily payments, fees, commissions and failures](docs/screenshots/admin-dashboard.jpg) |
| **Audit log (append-only)** | **Customer home: wallet from the ledger** |
| ![Audit log of money movements](docs/screenshots/admin-audit-log.jpg) | ![Customer home with wallet balance](docs/screenshots/customer-wallet.jpg) |

---

## Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Validation, Actuator) |
| Modularity | Spring Modulith (modular monolith with enforced module boundaries) |
| Database | PostgreSQL 18, schema managed by Flyway migrations |
| Tests | JUnit 5, Mockito, AssertJ, MockMvc, Testcontainers (real PostgreSQL in tests) |
| Build | Maven 3.9 via the Maven Wrapper (`mvnw`), no local Maven install needed |
| Frontend | React 19 + TypeScript, Vite, oxlint |
| Containers | Docker, Docker Compose |
| CI/CD | GitHub Actions (build, lint, test, coverage, images, local deploy) |
| Design docs | PlantUML / Mermaid sources in `docs/design/` |

Phase 2 adds springdoc-openapi (Swagger UI), Resilience4j (timeouts and retries), RabbitMQ for
Notifications (transactional outbox), a JaCoCo coverage gate (70% line coverage on domain packages; the
build fails below it), and mock biller services.

---

## Prerequisites

| Tool | Version | Check |
|---|---|---|
| JDK | 21 or newer (the code targets Java 21) | `java -version` |
| Docker Desktop | running | `docker info` |
| Node.js | 20.19+ or 22.12+ (frontend only) | `node -v` |
| Git | any recent | `git --version` |

You do **not** need to install Maven.

---

## Quick start

### Phase 2 quick start

1. **Frontend with MSW mocks (no backend required):**
   ```bash
   cd frontend
   npm install
   npm run dev:mock
   ```
   Open http://localhost:5173 and click any demo user chip (password: `demo`). Append `?scenario=empty` or `?scenario=error` to preview empty and error states.

2. **Full stack (PostgreSQL, RabbitMQ, mock billers, backend and frontend):**
   ```bash
   docker compose up -d --build
   ```
   Open the React application at http://localhost:5173. Its `/api/*` and `/actuator/*` requests are
   reverse-proxied to the backend container. The API is also available directly at
   http://localhost:8080 and Swagger UI is at http://localhost:8080/swagger-ui.html. See
   [docs/conventions.md](docs/conventions.md) for API, database, and frontend conventions.

### Demo users

| Username | Role | Password |
|---|---|---|
| `customer` | `CUSTOMER` | `demo` (`PAYLINK_DEMO_PASSWORD`) |
| `agent` | `AGENT` | `demo` |
| `support` | `SUPPORT` | `demo` |
| `admin` | `ADMIN` | `demo` |

```bash
git clone https://github.com/MrQuartz99/PayLink.git
cd PayLink

# Build and start the complete stack (frontend http://localhost:5173)
docker compose up -d --build
```

Check it is alive:

```bash
curl http://localhost:8080/actuator/health
# {"groups":["liveness","readiness"],"status":"UP"}
```

To run the backend directly on your host during development (with hot reload / IDE debugging) instead of inside Docker:

```bash
docker compose up -d postgres
cd backend
./mvnw spring-boot:run          # Windows PowerShell: .\mvnw.cmd spring-boot:run
```

Optional, the frontend (http://localhost:5173) in a second terminal:

```bash
cd frontend
npm install
npm run dev
```

In development Vite forwards `/api/*` and `/actuator/*` to the backend on port 8080, so no CORS setup is needed.

---

## Running from IntelliJ IDEA

1. **File → Open** and select `backend/pom.xml`, then **Open as Project**.
2. **Settings → Build Tools → Maven → Maven home path**: choose **Use Maven wrapper**.
3. **Project Structure → Project**: SDK 21 or newer, language level 21.
4. Start the database (`docker compose up -d postgres`) and run `BackendApplication`.

Alternatively run `TestBackendApplication` (under `src/test`). It starts its own throwaway PostgreSQL
through Testcontainers, so you only need Docker running.

Open the `frontend/` folder in VS Code or WebStorm.

---

## Everyday commands

| Task | Command |
|---|---|
| Start / stop the database | `docker compose up -d postgres` / `docker compose down` |
| Wipe the database | `docker compose down -v` |
| Open a SQL shell | `docker exec -it paylink-postgres psql -U paylink -d paylink` |
| Backend tests | `cd backend && ./mvnw test` |
| Full backend check (what CI runs) | `cd backend && ./mvnw verify` |
| Backend lint check / auto-format | `cd backend && ./mvnw spotless:check` / `./mvnw spotless:apply` |
| Build the backend jar | `cd backend && ./mvnw package` |
| Frontend dev server | `cd frontend && npm run dev` |
| Frontend lint / build | `cd frontend && npm run lint && npm run build` |

Backend tests need Docker running, because Testcontainers starts PostgreSQL for them.

---

## Configuration

The backend reads `backend/src/main/resources/application.yaml`. Defaults match `docker-compose.yml`
and can be overridden with environment variables:

| Variable | Default | Used by |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/paylink` | backend |
| `DB_USER` | `paylink` | backend |
| `DB_PASSWORD` | `paylink` | backend |
| `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` | `paylink` | docker compose |
| `POSTGRES_PORT` | `5432` | docker compose (host port) |
| `FRONTEND_PORT` | `5173` | frontend (host port) |

To change them locally, copy `.env.example` to `.env` (git-ignored). These are local development values only.

Business rules (fees, limits, timeouts, retries, promotions) belong in configuration too, never in code.
See [AGENTS.md](AGENTS.md).

### Troubleshooting

| Problem | Fix |
|---|---|
| `Failed to configure a DataSource` | The database is not running: `docker compose up -d postgres` |
| Port 5432 already in use | Another PostgreSQL is running. Set `POSTGRES_PORT=5433` in `.env` and `DB_URL=jdbc:postgresql://localhost:5433/paylink` |
| IntelliJ shows Spring classes in red / "Unable to create injector" | Set Maven home to **Use Maven wrapper**, then **Reload All Maven Projects** |
| `Could not find a valid Docker environment` in tests | Start Docker Desktop |
| `./mvnw: bad interpreter` or `\r` errors | The file got Windows line endings; run `git checkout -- backend/mvnw` |

---

## Repository layout

```
PayLink/
├── backend/                   Spring Boot application (com.paylink)
│   ├── src/main/java/com/paylink/
│   │   ├── accounts/          wallets, ledger, holds, top-ups, refunds
│   │   ├── catalog/           billers and services
│   │   ├── payments/          payment life cycle, idempotency
│   │   ├── integration/       one adapter per biller
│   │   ├── fees/              fee and commission strategies
│   │   ├── notifications/     SMS / email / push with retry
│   │   ├── fraud/             limit, velocity and block rules
│   │   └── reconciliation/    settlement comparison
│   ├── src/main/resources/
│   │   ├── application.yaml
│   │   └── db/migration/      Flyway migrations (V1__..., V2__...)
│   └── src/test/              unit, integration and hard-case tests
├── frontend/                  React + Vite client
├── mock-billers/              ElectroCo, AquaCo, TopUpNet, NetCo mocks (Phase 2)
├── docs/
│   ├── requirements.md        user stories, NFRs, decisions
│   ├── design/                PlantUML / Mermaid diagrams
│   ├── adr/                   architecture decision records
│   └── prompt-log.md          AI prompt log
├── .github/workflows/         CI/CD pipeline
├── docker-compose.yml
├── AGENTS.md                  team and AI workflow rules
└── README.md
```

Module packages are created as the features are built.

---

## Project phases

| Phase | Due | Deliverables |
|---|---|---|
| 1. Requirements, design, DevOps foundation | Wed 25 Nov | Requirements pack, design diagrams, Docker + CI skeleton, prompt log (tag `phase-1`) |
| 2. Final system | Fri 18 Dec | Working system, tests and coverage, 5 design patterns, ADRs, event-driven evolution, ElectroCo v2 change, local deployment pipeline, report, demo (tag `final`) |
| Individual discussion | from Sat 19 Dec | Live change and questions |

---

## Contributing

Short version: issue → branch → small conventional commits → PR → green CI + one teammate's review → merge.
Never push to `main`. The details are in [AGENTS.md](AGENTS.md).
