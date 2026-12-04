# SM-038 · Production configuration, health probes and graceful shutdown

| Field | Value |
|---|---|
| **Task ID** | SM-038 |
| **Type** | DevOps |
| **Title** | A `prod` profile with no unsafe defaults, liveness/readiness probes, safe actuator exposure, documented env vars |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-012, SM-024, SM-037 |

## User story

As an **operations engineer**, I want **the production configuration to be safe by default and fully driven by environment variables**, so that **we never ship dev passwords, debug output or exposed internals to production**.

## Acceptance criteria

- [ ] `application-prod.yaml` exists. In `prod`:
  - DB URL/user/password and `JWT_SECRET` have **no defaults** — missing → startup fails with a clear message;
  - SQL logging off, `show-details` for health **never** (or only when authorized), actuator web exposure limited to `health` and `info`;
  - health **probes** available at `/actuator/health/liveness` and `/actuator/health/readiness`;
  - graceful shutdown with a timeout (e.g. 20 s) so in-flight requests finish during deploys;
  - forwarded headers handled correctly (the app will run behind a proxy/load balancer);
  - connection pool size set explicitly (and the reason noted).
- [ ] `application.yaml` (base) contains **no** dev-only values anymore — dev defaults live in `application-dev.yaml`.
- [ ] `docs/configuration.md` lists **every** environment variable: name, purpose, required?, example (fake), which profile.
- [ ] Tests with `@ActiveProfiles("prod")` (+ Testcontainers + test secret supplied via test properties) prove: `/actuator/env` and `/actuator/beans` → 404; `/actuator/health` has no `components` details; readiness/liveness → 200.
- [ ] `/actuator/info` shows the app version and Git commit (via `build-info` and the git-commit-id Maven plugin, or your own approach).
- [ ] CI green.

---

## Lesson

### 1. Config that comes from the environment (the "12-factor" idea)

The **same image** runs everywhere; only the **environment** differs. So:
- no environment-specific values baked into the image;
- secrets never in Git — not even "temporarily";
- **fail fast**: a missing required setting should stop the app at startup, not cause a strange error at 3 a.m.

Spring's property precedence (highest wins, simplified): command-line args → environment variables → `application-{profile}.yaml` → `application.yaml`.

### 2. Liveness vs readiness

| Probe | Question | If it fails, the platform… |
|---|---|---|
| **Liveness** | "Is the process alive or stuck?" | restarts the container |
| **Readiness** | "Can it handle traffic right now?" | stops sending it requests (but doesn't restart) |

Don't put the **database** into liveness: a short DB outage would make the platform restart all your (healthy) app instances in a loop. Readiness is the right place for "DB reachable?".

### 3. Graceful shutdown

On deploy, the platform sends `SIGTERM`. With graceful shutdown, the server stops accepting new requests and waits (up to a timeout) for running ones to finish. Without it, a checkout could be cut in half (well — rolled back, thanks to transactions, but the customer sees an error).

### 4. Actuator exposure

Actuator endpoints like `env`, `beans`, `configprops`, `heapdump` reveal internals — some even secrets. In production, expose only what monitoring needs.

### Worked example (library `application-prod.yaml`, shape only)

```yaml
spring:
  datasource:
    url: ${LIB_DB_URL}            # no default → required
    username: ${LIB_DB_USER}
    password: ${LIB_DB_PASSWORD}
    hikari:
      maximum-pool-size: 10
  lifecycle:
    timeout-per-shutdown-phase: 20s

server:
  shutdown: graceful
  forward-headers-strategy: framework

management:
  endpoints:
    web:
      exposure:
        include: health, info
  endpoint:
    health:
      show-details: never
      probes:
        enabled: true

library:
  jwt:
    secret: ${LIB_JWT_SECRET}
```

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Prod starts with dev DB credentials | Defaults like `${DB_PASSWORD:freshcart}` still in the **base** file. |
| `Could not resolve placeholder 'JWT_SECRET'` in tests with the prod profile | Supply test values via `@SpringBootTest(properties = …)` or `@DynamicPropertySource`. |
| Readiness probe 404 | Probes not enabled (they're automatic only on Kubernetes). |
| Wrong client IPs / `http` instead of `https` in generated links behind a proxy | Forwarded headers not handled. |

---

## Step-by-step guide (short)

1. Branch `chore/SM-038-prod-config`.
2. Move every default to `application-dev.yaml`; run tests (Testcontainers config shouldn't need defaults).
3. Write `application-prod.yaml`. Run the Docker image with `SPRING_PROFILES_ACTIVE=prod` and **without** `JWT_SECRET` → clear failure. Then with all vars → healthy.
4. Probe & exposure tests; `info` with version + commit.
5. `docs/configuration.md`.
6. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — build info</summary>

The `spring-boot-maven-plugin` has a `build-info` goal; Actuator's `info` endpoint picks it up automatically (with `management.info.build.enabled`, on by default when the file exists).
</details>

## Definition of done

Prod profile, tests, configuration doc merged via PR. CI green.

## Self-check before opening the PR

- [ ] `grep -rn ":freshcart}" src/main/resources/application.yaml` finds nothing.
- [ ] I can explain liveness vs readiness and why the DB isn't in liveness.
