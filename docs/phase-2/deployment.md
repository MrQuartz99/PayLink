# Pipeline, local deployment and deployment comparison (brief section 4 items 6 and 7)

## Pipeline

`.github/workflows/ci.yml` runs on every push and every pull request into `main`:

| Job | Runs on | What it does |
|---|---|---|
| Backend | GitHub-hosted Ubuntu | Spotless lint, compile, all unit and Testcontainers integration tests, JaCoCo report; **fails below 70% line coverage on `*.domain` packages** |
| Frontend | GitHub-hosted Ubuntu | `npm ci`, oxlint, type-check and Vite build |
| Docker | GitHub-hosted Ubuntu | builds every image, starts the full Compose stack with `--wait`, curls both health endpoints, tears it down |
| **Deploy (main only)** | **self-hosted runner labelled `paylink-local`** | after the three jobs pass on a push to `main`: `bash scripts/deploy-local.sh` |

A run on `main` is never cancelled halfway by a newer push (`cancel-in-progress` is off for
`main`), and deploys run one at a time (`concurrency: deploy-local`).

## Local deployment

`scripts/deploy-local.sh` deploys the commit that was checked out, on the deploy machine:

1. **Backup.** `pg_dump` of the running database to `~/paylink-backups/paylink-<time>.sql`.
2. **Keep the current version.** Tags the running `paylink-backend`, `paylink-frontend` and
   `paylink-mock-billers` images as `:rollback`.
3. **Deploy.** `docker compose -p paylink up --detach --build --wait`.
4. **Health check.** Up to 30 tries, 5 s apart: `GET :8080/actuator/health` must return
   `"status":"UP"` (it includes the database) and `GET :5173/health` must return 200.
5. **Automatic rollback.** If step 3 or 4 fails, the `:rollback` images are tagged back to
   `:latest`, the stack is restarted without building, and the health check runs again. The job
   fails, so the red run on `main` shows that the deploy did not happen.

Tested on 18 December 2026 on the team laptop (Docker Desktop, Windows 11): normal deploy passed the
health check on the first try; a forced health-check failure triggered the rollback; a manual
`--rollback` restored the previous images and passed the health check.

### Rollback (documented step)

| Situation | What to do |
|---|---|
| The deploy failed its health check | Nothing: the script already rolled back. Read the job log (`docker compose logs backend` is printed). |
| A bad version passed the health check | `bash scripts/deploy-local.sh --rollback` on the deploy machine (restores the images of the previous deploy), or revert the commit on `main` through a PR so the pipeline redeploys. |
| Data must go back too | Stop the backend, restore the backup: `docker exec -i paylink-postgres psql -U paylink -d paylink < ~/paylink-backups/<file>.sql` into an emptied database, then start the stack. |

Code rollback is safe for the schema because our Flyway migrations are additive and Flyway ignores
migrations newer than the code it runs (`*:future` is ignored by default). A migration that drops
or renames a column must be split into two releases (add new, then remove old) so the previous
image still works.

### Setting up the self-hosted runner (one time, done by the Quality & DevOps lead)

On the deploy laptop: GitHub → repository **Settings → Actions → Runners → New self-hosted
runner**, follow the commands shown, and add the label `paylink-local`. The machine needs Docker
Desktop running and Git Bash (the job uses `shell: bash`). Until a runner with that label is
online, the deploy job waits in the queue; the other jobs are not affected.

## Deployment comparison (one page)

We compare our local deployment with two AWS options for the same stack: backend, frontend, mock
billers, PostgreSQL and RabbitMQ. Prices are AWS on-demand, Linux, US East (N. Virginia), checked
on 18 December 2026; 1 month = 730 hours. They exclude data transfer and taxes.

| | **Local: Compose on a team laptop** (what we run) | **Cloud VM: one EC2 instance running the same Compose file** | **Managed containers: ECS on Fargate + RDS PostgreSQL** |
|---|---|---|---|
| **Cost** | No cloud bill; uses a laptop we already own (electricity only) | `t3.large` (2 vCPU, 8 GiB) ≈ $0.083/h ≈ **$61/month**, plus disk and backups | Backend task 1 vCPU / 2 GB ≈ $0.049/h ≈ $36/month per replica (×2 for availability ≈ $72), small frontend and mock tasks, `db.t4g.micro` RDS ≈ $12/month, plus a load balancer and a broker: **roughly $100–150/month** |
| **Scaling** | None. One machine; we measured 100 payments/s on 12 CPUs, and that is the ceiling | Vertical only (bigger instance, with a restart). Compose cannot spread over machines | Horizontal: the stateless backend scales on CPU or request count; the database scales separately (bigger class, read replica) |
| **Availability** | Down when the laptop sleeps, loses power or leaves the network. Not reachable by real users | One instance and one disk: a host failure is an outage; we must manage backups ourselves | Tasks restart automatically across zones; RDS gives automated backups and a Multi-AZ option (extra cost) |
| **Operational risk** | Lowest setup risk, full control, fast feedback; but the deploy depends on one person's machine | We patch the OS, Docker and PostgreSQL ourselves; secrets live on the VM; the same Compose file means little new to learn | More moving parts to learn (task definitions, IAM roles, VPC, load balancer). Wrong IAM or network settings are a security risk. Less to patch |
| **Fit for PayLink** | Right for the course: the brief asks for a local deploy, and it costs nothing | A sensible first step to a real pilot: same files, real URL | What we would choose for real money traffic: replicas, managed backups, no host to patch |

**Our choice and why.** For the course we deploy locally: it meets the brief, costs nothing and
gives us a deploy-and-roll-back loop we fully control. Moving to production, we would go to
Fargate + RDS rather than a single VM, because a payment service can't accept a single host as a
point of failure, and the backend is already stateless (all state is in PostgreSQL and the outbox),
which is what horizontal scaling needs.

Sources: [AWS Fargate pricing](https://aws.amazon.com/fargate/pricing/) ($0.000011244 per vCPU-second,
$0.000001235 per GB-second), [EC2 T3 instances](https://aws.amazon.com/ec2/instance-types/t3/)
(`t3.large` $0.0835/h), [RDS for PostgreSQL pricing](https://aws.amazon.com/rds/postgresql/pricing)
and [Spare Cores `db.t4g.micro`](https://sparecores.com/database/aws/db.t4g.micro) (≈ $0.016/h).
