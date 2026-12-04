# SM-003 · Connect Spring Boot to PostgreSQL and add Flyway migrations

| Field | Value |
|---|---|
| **Task ID** | SM-003 |
| **Type** | DevOps |
| **Title** | Connect the app to PostgreSQL, manage the schema with Flyway, expose a DB health check |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-001, SM-002 |

## User story

As a **developer**, I want **the application to connect to PostgreSQL and create its tables from versioned SQL scripts**, so that **every environment (my laptop, CI, production) has exactly the same schema, and schema changes are reviewed like code**.

## Acceptance criteria

- [ ] `pom.xml` contains: `spring-boot-starter-data-jpa`, the PostgreSQL JDBC driver (`org.postgresql:postgresql`, runtime scope), `spring-boot-starter-flyway`, `org.flywaydb:flyway-database-postgresql`, and `spring-boot-starter-actuator`.
- [ ] `application.properties` is converted to `application.yaml` (one format only — delete the `.properties` file).
- [ ] The datasource URL, username and password are configured, and username/password can be **overridden by environment variables** `DB_USERNAME` / `DB_PASSWORD` (with the dev values as defaults).
- [ ] `spring.jpa.hibernate.ddl-auto` is `validate` and `spring.jpa.open-in-view` is `false`.
- [ ] A first migration `src/main/resources/db/migration/V1__create_stores.sql` creates a `stores` table and inserts 3 stores (FreshCart is a supermarket chain — stores are where members will pick up orders later):

  | column | type / rule |
  |---|---|
  | `id` | `BIGINT`, generated identity, primary key |
  | `name` | text up to 100 chars, required, unique |
  | `city` | text up to 80 chars, required |
  | `opened_on` | `DATE`, required |

- [ ] On startup, the log shows Flyway applying `V1`, and `\dt` in psql shows `stores` and `flyway_schema_history`.
- [ ] `GET /actuator/health` returns `{"status":"UP", ...}` and, in the details, `db` is `UP`.
- [ ] `./mvnw verify` passes (with the database container running).

---

## Lesson

### 1. How Java talks to a database

```
Your code ──▶ Spring Data JPA ──▶ Hibernate (JPA) ──▶ JDBC ──▶ HikariCP pool ──▶ PostgreSQL driver ──▶ PostgreSQL
                     (later)          (later)
```

- **JDBC** is Java's standard low-level API for SQL ("send this SQL string, give me rows").
- A **DataSource** is the object that hands out database connections. Boot creates one automatically from `spring.datasource.*` properties.
- **HikariCP** is the **connection pool** Boot uses by default. Opening a DB connection is slow, so the pool keeps ~10 open and lends them out. Analogy: a shopping-cart corral — you borrow a cart and return it; nobody builds a new cart for each customer.
- **JPA/Hibernate** maps Java objects to tables (we start using it in SM-005).

A JDBC URL looks like: `jdbc:postgresql://HOST:PORT/DATABASE` → `jdbc:postgresql://localhost:5432/freshcart`.

### 2. `application.yaml` and property placeholders with defaults

YAML is just a nicer way to write the same properties. These are equivalent:

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/library
```
```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/library
```

**Placeholders with defaults:** `${LIB_DB_USER:librarian}` means "use the environment variable `LIB_DB_USER` if it is set, otherwise `librarian`". This lets the same file work on your laptop (defaults) and in production (real values from the environment).

### 3. Why Flyway (and why `ddl-auto: validate`)?

Hibernate *can* create tables from your Java classes (`ddl-auto: update`). That's fine for a demo but dangerous for real projects: you can't review what it does, it never deletes or renames safely, and production would drift from dev.

**Flyway** runs plain SQL files in version order and records what it ran:

```
db/migration/
  V1__create_stores.sql       ← applied on first start
  V2__create_products.sql     ← applied later (SM-005)
  V3__...                     ← and so on

table flyway_schema_history
 version | description    | checksum  | success
 1       | create stores  | 12345678  | t
```

Rules:
- File name: `V<version>__<description>.sql` — **two underscores**.
- **Never edit a migration that has already run** anywhere shared (main, CI, production). Flyway stores a checksum; if the file changes, startup fails. To change a table, write a **new** migration.
- With `ddl-auto: validate`, Hibernate only *checks* that your entities match the tables Flyway created. If they don't, the app refuses to start — a useful early warning.

### 4. `open-in-view: false` (just set it for now)

By default Spring keeps a DB session open for the whole HTTP request, which hides performance problems. Turning it off now prevents bad habits; you'll see why it matters in SM-008 and Sprint 4.

### 5. Spring Boot Actuator

Actuator adds operational endpoints like `/actuator/health` and `/actuator/info`. Because you have a DataSource, health automatically includes a **db** check (it runs a tiny query). Monitoring and load balancers will use this later.

### 6. Identity columns and constraints (SQL)

```sql
-- Library example, not FreshCart
CREATE TABLE branches (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       VARCHAR(100) NOT NULL UNIQUE,
    opened_on  DATE NOT NULL
);
```
- `GENERATED ALWAYS AS IDENTITY` — the database generates the id (the modern replacement for `serial`).
- `NOT NULL`, `UNIQUE`, `PRIMARY KEY` are **constraints**: the database rejects bad data even if your Java code has a bug. Constraints are your last line of defence.

### Worked example (different domain: library app config + migration)

```yaml
# library app application.yaml
spring:
  application:
    name: library
  datasource:
    url: jdbc:postgresql://localhost:5433/library
    username: ${LIB_DB_USER:librarian}
    password: ${LIB_DB_PASSWORD:secret}
  jpa:
    hibernate:
      ddl-auto: validate
    open-in-view: false

management:
  endpoint:
    health:
      show-details: always   # fine for local dev; we'll restrict it in production (Sprint 5)
```

```sql
-- library: src/main/resources/db/migration/V1__create_branches.sql
CREATE TABLE branches (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name      VARCHAR(100) NOT NULL UNIQUE,
    opened_on DATE NOT NULL
);

INSERT INTO branches (name, opened_on) VALUES
    ('Central', '2001-05-14'),
    ('Riverside', '2015-09-01');
```

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `Connection to localhost:5432 refused` | The DB container isn't running, or you mapped it to another host port (5433?). |
| `Failed to configure a DataSource: 'url' attribute is not specified` | YAML indentation is wrong, so `datasource` isn't under `spring`. Or the `.properties` file still exists and confuses you — keep one. |
| Flyway doesn't run at all, no `flyway_schema_history` table | In Boot 4 you need **`spring-boot-starter-flyway`** — `flyway-core` alone is no longer auto-configured. Also check the folder: `src/main/resources/db/migration`. |
| `Unsupported Database: PostgreSQL 18` | `flyway-database-postgresql` is missing. |
| `Migration checksum mismatch for migration version 1` | You edited V1 after it ran. Locally: `docker compose down -v` to reset. On shared environments: never edit — add V2. |
| File ignored by Flyway | Name has one underscore (`V1_create...`) or wrong case (`v1__`). |
| Health endpoint 404 | `spring-boot-starter-actuator` missing, or you called `/health` instead of `/actuator/health`. |

---

## Step-by-step guide

1. Branch: `chore/SM-003-postgres-flyway`. Start the DB: `docker compose up -d`.
2. **Add the dependencies** listed in the acceptance criteria. No `<version>` tags needed for Spring Boot-managed libraries (the parent pom manages them).
   ✅ *Check:* `./mvnw -q compile` succeeds.
3. **Convert to YAML.** Create `application.yaml` with `spring.application.name`, datasource, JPA settings, and actuator health details. Delete `application.properties`.
4. **Write `V1__create_stores.sql`** with the table from the acceptance criteria and 3 `INSERT`s (invent store names and cities).
5. **Run the app.**
   ✅ *Check (logs):* lines like `Migrating schema "public" to version "1 - create stores"` and `Successfully applied 1 migration`.
6. **Look inside the DB** with psql: `\dt`, `\d stores`, `SELECT * FROM stores;`, `SELECT version, description, success FROM flyway_schema_history;`
   ✅ *Check:* 3 stores; history shows version 1 with `success = t`.
7. **Call health:** `curl -s http://localhost:8080/actuator/health`
   ✅ *Check:* `"status":"UP"` and a `"db"` component with `"status":"UP"`. Now stop the DB (`docker compose stop`), call health again → `DOWN` (and the app logs errors). Start the DB again. You just saw health checks doing their job.
8. **Restart the app** a second time.
   ✅ *Check:* Flyway says `Schema "public" is up to date. No migration necessary.`
9. **Tests:** run `./mvnw verify`. The existing `contextLoads` test (from the skeleton) now needs the database, so keep the container running. Your SM-001 `@WebMvcTest` doesn't need the DB at all — notice the difference in startup time.
10. **SQL practice** (append to `docs/sql-practice/SM-003.sql`): try to insert a store with a duplicate name and one with a `NULL` city. Copy the error messages into comments. You've just tested your constraints.
11. Commit, push, PR.

## Hints

<details>
<summary>Hint 1 — the env-var-with-default syntax</summary>

It's `${NAME:default}` — a colon, no spaces. For example `${DB_USERNAME:freshcart}`.
</details>

<details>
<summary>Hint 2 — how do I know which dependencies Boot manages?</summary>

If you leave out `<version>` and Maven complains "dependencies.dependency.version is missing", that library isn't managed by Boot and needs a version. All five dependencies in this ticket *are* managed.
</details>

<details>
<summary>Hint 3 — contextLoads fails but the app runs fine</summary>

`@SpringBootTest` starts the whole app including the DataSource and Flyway. Is the DB container up? Does the test use the same `application.yaml`? Read the *first* "Caused by:" in the stack trace.
</details>

## Definition of done

- Dependencies, YAML config, `V1` migration and README notes merged via PR.
- `./mvnw verify` green locally.
- PR description includes "How to test" steps (start DB, run app, call health).

## Self-check before opening the PR

- [ ] Only `application.yaml` exists (no leftover `.properties`).
- [ ] `ddl-auto: validate` and `open-in-view: false` are set.
- [ ] I never edited V1 after sharing it (if I did locally, I reset with `down -v`).
- [ ] I can explain what HikariCP is in one sentence.
- [ ] My constraint-violation error messages are saved in the SQL practice file.
