# Temporal Pricing System

Java 21 / Spring Boot services for temporal price reads, audited base-price approvals, and promotion scheduling. The original repository is retained and completed in place. See [the resume audit](docs/resume-audit.md) for the baseline gaps and claims that still require historical or deployment evidence.

Local verification on 2026-11-28: **81 tests passed, zero failures/errors/skips**, all nine Compose containers healthy, both base-price and promotion end-to-end smoke checks passed. See [the verification record](docs/verification.md) and the repository Actions tab for remote CI results. EC2 has not been deployed.

## Implemented flows

```mermaid
flowchart LR
  A[Admin + JWT] --> B[Base price manager]
  B --> C[(PostgreSQL: request + audit + outbox)]
  C --> D[Kafka price events]
  D --> E[Snapshot writer]
  E --> F[(MySQL: price intervals)]
  E --> G[(Redis invalidation)]
  H[Price reader REST] --> F
  H --> G
  A --> I[Promotion service]
  I --> J[(PostgreSQL: promotion + audit + outbox)]
  J --> K[Kafka promotion events]
  K --> L[Promotion expander]
  L --> M[(PostgreSQL: temporal slices)]
```

Base-price approvals commit the request, audit record, and outbox atomically. The writer records aggregate versions and changes price intervals in one MySQL transaction; it invalidates Redis before acknowledging Kafka. Redelivery retries invalidation even if the database has already accepted the event. Intervals are half-open: `[startAtUtc, endAtUtc)`. Prices are integer cents and timestamps are UTC.

Promotions support draft, submit, review, publish and rollback with authenticated actors. The expander turns recurrence rules into time slices and extends the rolling horizon. **Combining promotion slices with base prices into final discounted prices remains a separate, unfinished pricing-engine feature.** The two event flows above are deliberately shown separately.

## Run the complete stack

Requirements: Docker Engine/Desktop with Compose v2, and enough memory for five JVMs plus MySQL, PostgreSQL, Kafka and Redis (allow about 6 GB). Python 3 is needed only for smoke verification. A local JDK is optional when building through Docker.

```bash
cp .env.example .env
docker compose up -d --build --wait --wait-timeout 300
python3 scripts/smoke.py --env-file .env
python3 scripts/smoke-promotions.py --env-file .env
```

On PowerShell, use `Copy-Item .env.example .env` and `python` in place of `python3`. The example credentials are for a local demonstration; `.env` is ignored by Git. Replacing the bootstrap password does not reset an already-created administrator in the database.

| Service | Host URL | Purpose |
| --- | --- | --- |
| price-reader | `http://127.0.0.1:8900` | JWT login, current prices, history, timelines, administrator writes |
| promotion-service | `http://127.0.0.1:8901` | Templates and promotion lifecycle |
| base-price-manager | `http://127.0.0.1:8903` | Audited base-price requests and approval transitions |
| promotion-expander | internal, 8902 | Kafka consumption and scheduled slice expansion |
| snapshot-writer | internal, 8904 | Kafka consumption and MySQL projection |

Health checks are exposed at `/actuator/health`. Only the three HTTP entry points are mapped to host loopback; databases, Redis, Kafka and gRPC are internal. Compose waits for healthy dependencies, including the writer's schema migration before the reader starts. [Docker startup-order documentation](https://docs.docker.com/compose/how-tos/startup-order/).

Useful commands:

```bash
docker compose ps
docker compose logs --tail=100 price-reader snapshot-writer
docker compose down
```

`down` stops this stack and preserves its named data volumes. The smoke script creates an isolated SKU and two price requests per run; its records are retained for inspection.

The promotion smoke additionally verifies separate creator/reviewer identities, Kafka publication, PostgreSQL time slices and rollback removal. It creates a temporary `ROLE_USER` database fixture using the configured administrator's password hash, then removes that fixture account in `finally`. Promotion and audit records remain. This fixture setup is test tooling, not a public registration feature.

## API example

1. `POST :8900/api/auth/login` with `{"username":"admin","password":"<bootstrap password>"}` returns the JWT as plain text. Send `Authorization: Bearer <token>` to subsequent requests.
2. `POST :8903/api/base-price-requests`:

```json
{
  "tenantId": 1, "storeId": 10, "skuId": 100,
  "userSegId": 0, "channelId": 1,
  "startAtUtc": "2026-11-01T00:00:00Z",
  "basePrice": 9.99, "currency": "CAD", "reason": "Initial price"
}
```

3. `POST :8903/api/base-price-requests/<id>/transitions` with `{"event":"APPROVE","expectedVersion":0}`. The response confirms approval; the Kafka/MySQL projection is eventually consistent.
4. `GET :8900/api/prices/current?tenantId=1&storeId=10&skuId=100&userSegId=0&channelId=1&at=2026-11-02T00:00:00Z` returns the effective price after projection.

See [reader API details](services/price_reader/README) and [the executable smoke script](scripts/smoke.py) for timelines and boundaries. JWT authorization is role based; this project does not claim full tenant isolation. gRPC remains a loopback-only legacy interface unless its binding is explicitly changed.

## Build and test

With JDK 21 and Docker running:

```bash
sh mvnw -B -ntp verify
python3 scripts/check-test-results.py
```

On Windows use `mvnw.cmd`. Unit and Mockito tests run without infrastructure; Testcontainers launches real MySQL, Redis and PostgreSQL instances and an embedded Kafka test checks the promotion JSON event contract. If Docker is absent, container tests explicitly skip; **the second command rejects skipped tests**, as does CI. It also rejects failures and missing reports.

To test from a Linux Maven container on Docker Desktop:

```bash
docker run --rm -v "${PWD}:/workspace" -v pricing-maven-cache:/root/.m2 -v /var/run/docker.sock:/var/run/docker.sock -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal -w /workspace maven:3.9.9-eclipse-temurin-21 mvn -B -ntp verify
```

Testcontainers is pinned to 1.21.4 for compatibility with newer Docker Engines. [Upstream release notes](https://github.com/testcontainers/testcontainers-java/releases/tag/1.21.4).

`Dockerfile` builds from source for local use. `Dockerfile.runtime` packages the exact JARs produced by a successful verification job, so CI does not recompile different code after testing:

```bash
docker build -f Dockerfile.runtime --build-arg SERVICE=price_reader -t temporal-pricing/price_reader:local .
```

The original catalog, tag and BFF modules remain in the Maven reactor and compile/test, but are scaffolding and are not included in the pricing deployment.

## GitHub Actions and EC2

The [workflow](.github/workflows/ci.yml) verifies all modules, rejects skipped tests, builds the tested JARs, starts the complete stack, and runs the HTTP/Kafka/database smoke tests. Only successful runs on `main` publish GHCR images under `ghcr.io/<owner>/temporal-pricing/<service>`, tagged by the immutable commit SHA. Pull requests never publish or deploy. EC2 deployment requires an explicit manual opt-in; a push alone never deploys. [GitHub registry publishing documentation](https://docs.github.com/en/actions/tutorials/publish-packages/publish-docker-images).

EC2 deployment is configured but has **not been executed or verified in AWS**. To enable it on an existing Linux EC2 instance:

1. Install Docker Engine, Compose v2 and Python 3. Give the deployment user permission to run Docker. This single-node setup is for a portfolio/demo deployment, not a highly available production cluster.
2. Create `~/temporal-pricing/.env` on the instance with distinct passwords and a randomly generated JWT secret of at least 32 bytes. Do not upload this file to the repository. If GHCR packages are private, authenticate Docker on the instance with a read-only package token.
3. Configure the GitHub `production` environment and secrets `EC2_HOST`, `EC2_USER`, `EC2_SSH_KEY`, and `EC2_KNOWN_HOSTS`. Obtain the host key through a trusted channel; the workflow requires pinned SSH host verification.
4. Set repository variable `DEPLOY_EC2=true`, then manually run the workflow on `main` with the `deploy_ec2` input checked (default: false). After verification succeeds, it copies the Compose/deployment files, pulls the tested images, waits for health, and runs smoke verification on the instance. Failed deployments attempt to restore the previously recorded image tag. Database migration rollback is not automatic, so migrations must remain backward compatible.
5. Use SSH forwarding to access loopback ports, e.g. `ssh -L 8900:127.0.0.1:8900 user@host`. Add an authenticated HTTPS reverse proxy before exposing an API publicly; do not open database ports.

No AWS infrastructure is provisioned automatically and no cloud spending is required to run the local project. An actual green GitHub run and EC2 health/smoke result are needed before describing this as a completed cloud deployment.
