# SM-022 · Integration tests with Testcontainers

| Field | Value |
|---|---|
| **Task ID** | SM-022 |
| **Type** | Test |
| **Title** | Give tests their own throw-away PostgreSQL via Testcontainers; add repository slice tests |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-004 (CI), SM-012, SM-019, SM-021 |

## User story

As a **developer**, I want **every test run to start with a fresh, real PostgreSQL that nobody else touches**, so that **tests behave the same on my laptop and in CI, and never depend on my local dev data**.

## Acceptance criteria

- [ ] Test dependencies added: `spring-boot-testcontainers`, `org.testcontainers:testcontainers-postgresql`, `org.testcontainers:testcontainers-junit-jupiter`, plus the slice test starters you use (`spring-boot-starter-data-jpa-test`, `spring-boot-starter-jdbc-test`).
- [ ] One shared test configuration class starts `postgres:18` with **`@ServiceConnection`** — no hard-coded URLs/ports in tests.
- [ ] **All** tests that need a DB use it. Tests pass with the Docker Compose DB **stopped**.
- [ ] The PostgreSQL **service container is removed** from `.github/workflows/ci.yml`; CI still green.
- [ ] At least one **`@DataJpaTest`** (e.g. for the product search specifications or the cart repository) and one **`@JdbcTest`** (for `ReportRepository`) exist, using the container — not an in-memory DB.
- [ ] Flyway migrations run inside the container, so tests use the exact production schema.
- [ ] README "Running tests" section: "Docker must be running; no other setup needed".
- [ ] The test suite takes less than ~2× its previous time (the container is shared between test classes, not restarted for each).

---

## Lesson

### 1. What Testcontainers does

A Java library that starts Docker containers **from your test code** and stops them afterwards.

```
./mvnw verify
   │
   ├─ Spring test context starts
   │     └─ @Bean PostgreSQLContainer  → docker run postgres:18 (random free port)
   │     └─ @ServiceConnection         → Spring Boot wires spring.datasource.* to that container
   │     └─ Flyway migrates the fresh DB
   ├─ all tests using this context run against it
   └─ JVM exits → container removed
```

Benefits: same DB engine and version as production; no shared state; no "please start Docker Compose first"; works in CI because GitHub's Ubuntu runners have Docker.

### 2. `@ServiceConnection`

Before Spring Boot 3.1 you had to copy the container's random URL/port into properties by hand. Now:

```java
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfig {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:18"));
    }
}
```
(Testcontainers 2.x: the class lives in `org.testcontainers.postgresql`. Older tutorials use `org.testcontainers.containers.PostgreSQLContainer<?>` — that's 1.x.)

Then in tests: `@SpringBootTest @Import(TestcontainersConfig.class)`. Spring caches the application context between test classes with the **same configuration**, so the container is started **once** and reused.

### 3. Slice tests for the persistence layer

| Annotation | Starts | Use for |
|---|---|---|
| `@DataJpaTest` | JPA, repositories, Flyway; transactional + rollback per test | repository methods, specifications, JPQL |
| `@JdbcTest` | DataSource, `JdbcClient`/`JdbcTemplate`, Flyway | raw SQL repositories (`@Import` your repository class) |
| `@SpringBootTest` | everything | full flows |

By default these slices try to **replace** your DataSource with an embedded in-memory DB. You don't have one (and don't want one — H2 is not PostgreSQL!). Tell them to keep yours:

```java
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfig.class)
class BookRepositoryTest { ... }
```

### 4. Keeping contexts shared

Every different combination of test configuration (different `@Import`, `@MockitoBean`, properties, profiles) creates a **new** context — and a new container. To keep the suite fast, keep test configuration consistent. A common trick: an abstract base class (`AbstractIntegrationTest`) that carries the annotations.

### Worked example (library)

```java
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({TestcontainersConfig.class, LibraryReportRepository.class})
@Sql("/fixtures/library-loans.sql")
class LibraryReportRepositoryTest {

    @Autowired LibraryReportRepository reports;

    @Test
    void countsLoansPerBranchInRange() {
        var rows = reports.loansPerBranch(Instant.parse("2026-03-01T00:00:00Z"),
                                          Instant.parse("2026-04-01T00:00:00Z"));
        assertThat(rows).extracting(LoansPerBranchRow::branchName, LoansPerBranchRow::loanCount)
                        .containsExactly(tuple("Central", 3L), tuple("Riverside", 1L));
    }
}
```

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `Could not find a valid Docker environment` | Docker Desktop isn't running (or on Windows, WSL 2 backend not enabled). |
| `Failed to replace DataSource with an embedded database for tests` | Missing `@AutoConfigureTestDatabase(replace = NONE)` on a slice test. |
| `cannot find symbol PostgreSQLContainer` / package not found | Testcontainers 2 artifact/package names differ from 1.x tutorials. |
| Each test class starts a new container (slow) | Different test configurations → different contexts. Unify via a base class. |
| Tests still pass only when Compose DB runs | Some test class doesn't import the Testcontainers config and still uses `application.yaml`'s localhost URL. Stop Compose and look at which tests fail. |
| `@DataJpaTest` can't find your custom repository dependency (e.g. a `Clock`) | Slices only load JPA components. `@Import` what's missing. |

---

## Step-by-step guide (short)

1. Branch `test/SM-022-testcontainers`.
2. Add dependencies and the config class. Convert **one** integration test; run it with Compose **stopped**. ✅ The log shows Testcontainers pulling/starting `postgres:18`.
3. Convert the rest (base class recommended). Delete anything that assumed local data.
4. Add the `@DataJpaTest` and `@JdbcTest` classes.
5. Remove the `services:` block from CI. Push. ✅ CI log shows Testcontainers starting the DB.
6. Compare suite durations before/after (`./mvnw verify` prints total time).
7. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — reusing the dev app with Testcontainers (optional)</summary>

Spring Boot can start your app locally using the test container config (`SpringApplication.from(FreshcartApplication::main).with(TestcontainersConfig.class).run(args)` in a test-scope `main`). Nice for demos; not required.
</details>

<details>
<summary>Hint 2 — which existing tests can stay as they are?</summary>

`@WebMvcTest`s with mocked services and pure unit tests don't need a DB — leave them alone. Only tests that touch the DB need the container.
</details>

## Definition of done

All DB tests on Testcontainers, slice tests added, CI without service container — merged via PR. CI green.

## Self-check before opening the PR

- [ ] `docker compose stop` → `./mvnw verify` still green.
- [ ] Only one container start in the test log (or a very good reason for more).
- [ ] No H2 anywhere.
