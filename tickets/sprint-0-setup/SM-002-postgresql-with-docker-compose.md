# SM-002 · Run PostgreSQL locally with Docker Compose

| Field | Value |
|---|---|
| **Task ID** | SM-002 |
| **Type** | DevOps |
| **Title** | Run PostgreSQL 18 locally with Docker Compose and connect to it with `psql` |
| **Estimated difficulty** | ●○○○○ (1/5) |
| **Builds on** | SM-001 |

## User story

As a **developer**, I want **one command that starts a PostgreSQL database for FreshCart**, so that **every developer (and later CI) uses the same database version and settings, without installing PostgreSQL by hand**.

## Acceptance criteria

- [ ] A file `compose.yaml` exists in the project root.
- [ ] `docker compose up -d` starts a container running **PostgreSQL 18** with:
  - database `freshcart`, user `freshcart`, password `freshcart` (dev-only values),
  - port 5432 published on the host (or 5433 if 5432 is taken on your machine — document it in the README),
  - a **named volume** so data survives `docker compose down` / `up`,
  - a **healthcheck** using `pg_isready`.
- [ ] `docker compose ps` shows the container as `healthy` within ~30 seconds.
- [ ] You can open a SQL prompt with `docker compose exec postgres psql -U freshcart -d freshcart` (service name may differ).
- [ ] The project `README.md` has a short "Run the database locally" section with the commands.
- [ ] You completed the **SQL warm-up** below and saved your queries in `docs/sql-practice/SM-002-warmup.sql`.

---

## Lesson

### 1. Docker in 90 seconds

| Word | Meaning | Analogy |
|---|---|---|
| **Image** | A read-only template: OS files + PostgreSQL installed. e.g. `postgres:18` | A recipe / class |
| **Container** | A running instance of an image | A cooked dish / object |
| **Port mapping** `"5432:5432"` | `HOST:CONTAINER` — traffic to your laptop's port 5432 goes into the container's 5432 | A mail-forwarding address |
| **Volume** | Storage that lives *outside* the container, so data survives when the container is deleted | An external hard drive |
| **Environment variables** | Settings passed into the container at start | Arguments to a constructor |

**Docker Compose** describes one or more containers in a YAML file, so you don't have to remember long `docker run ...` commands.

```
your laptop
┌──────────────────────────────────────────┐
│ Spring Boot app (later)  ──▶ localhost:5432
│                                 │ port mapping
│   ┌─────────────── Docker ──────▼──────┐ │
│   │ container "postgres" :5432         │ │
│   │   data dir ──▶ named volume        │ │
│   └────────────────────────────────────┘ │
└──────────────────────────────────────────┘
```

### 2. YAML survival rules

- Indentation is **spaces only**, and it carries meaning (like Python).
- `key: value` for maps, `- item` for lists.
- Quote port mappings (`"5432:5432"`) — unquoted `xx:yy` can be misread as a number in base 60 by some YAML parsers.

### 3. PostgreSQL 18 image: the volume path changed

Older tutorials mount the volume at `/var/lib/postgresql/data`. **From PostgreSQL 18 the official image expects the mount at `/var/lib/postgresql`** (it stores data in a version-specific subfolder below that). Using the old path makes the container fail to start or silently write to the wrong place. Many blog posts you'll find are still for v17 — always check the version.

### 4. Healthchecks

A container can be *running* but PostgreSQL inside it may not be *ready* yet. A healthcheck runs a command periodically; `pg_isready` answers "is the server accepting connections?". Other tools (later: CI, the app container) can wait until the DB is `healthy`.

### 5. `psql` basics

| Command | What it does |
|---|---|
| `\l` | list databases |
| `\dt` | list tables in the current schema |
| `\d table_name` | describe a table (columns, types, constraints) |
| `\x` | toggle "expanded" display (handy for wide rows) |
| `\q` | quit |

SQL statements end with `;`. If psql shows `freshcart-#` instead of `freshcart=#`, it's waiting for you to finish a statement — type `;` and Enter.

### Worked example (different domain: a library's Redis cache + a different Postgres)

```yaml
# compose.yaml for a *library* project — NOT FreshCart
services:
  library-db:
    image: postgres:17            # note: an older version → old volume path
    environment:
      POSTGRES_DB: library
      POSTGRES_USER: librarian
      POSTGRES_PASSWORD: secret
    ports:
      - "5433:5432"               # host port 5433 → container port 5432
    volumes:
      - library-data:/var/lib/postgresql/data   # v17 path! v18 is different (see lesson)
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U librarian -d library"]
      interval: 5s
      timeout: 3s
      retries: 10

  cache:
    image: redis:8
    ports:
      - "6379:6379"

volumes:
  library-data:                   # declares the named volume
```

Connect: `docker compose exec library-db psql -U librarian -d library`

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `Bind for 0.0.0.0:5432 failed: port is already allocated` | Something else (often a locally installed PostgreSQL) already uses 5432. Use `"5433:5432"` and remember the new host port. |
| Container restarts in a loop; logs mention `/var/lib/postgresql/data` or "unused mount/volume" | You used the pre-18 volume path with the 18 image. |
| `Cannot connect to the Docker daemon` | Docker Desktop isn't running. Start it (on Windows make sure WSL 2 integration is enabled). |
| `FATAL: password authentication failed for user "freshcart"` after changing the password in `compose.yaml` | The `POSTGRES_*` variables are only used **the first time**, when the volume is empty. Old volume = old password. `docker compose down -v` deletes the volume (and **all data**) so it re-initialises. |
| `yaml: line 7: mapping values are not allowed in this context` | Indentation or a missing space after `:`. |
| `role "root" does not exist` when running `psql` | You forgot `-U freshcart`. |

---

## Step-by-step guide

1. **Create your branch:** `git checkout main && git pull && git checkout -b chore/SM-002-postgres-compose`

2. **Install/start Docker Desktop.** Run `docker version`.
   ✅ *Check:* you see both a **Client** and a **Server** section. No "Server" = Docker isn't running.

3. **Write `compose.yaml`** in the project root. Use the worked example as a pattern, but with FreshCart's values from the acceptance criteria, PostgreSQL **18**, and the **v18 volume path**.

4. **Start it:** `docker compose up -d`
   ✅ *Check:* `docker compose ps` → STATUS eventually shows `(healthy)`. If not, `docker compose logs postgres` (use your service name) and read the last 20 lines.

5. **Connect with psql:** `docker compose exec <service> psql -U freshcart -d freshcart`
   ✅ *Check:* you see the prompt `freshcart=#`. Type `select version();` — it mentions `PostgreSQL 18`.

6. **SQL warm-up** (save each query into `docs/sql-practice/SM-002-warmup.sql` with a short comment above it):
   1. Create a temporary practice table: `fruits(id serial primary key, name text not null, price numeric(6,2), in_season boolean)`.
   2. Insert 6 fruits with different prices, some in season.
   3. Select all fruits ordered by price, most expensive first.
   4. Select only fruits in season that cost less than 2.00.
   5. Count how many fruits are in season vs not (hint: `GROUP BY`).
   6. Update the price of one fruit, then select it to prove it changed.
   7. `DROP TABLE fruits;` — it was just practice; real tables come through migrations (SM-003).
   ✅ *Check:* each query returns what you expected. If one surprised you, write a comment about why.

7. **Prove data survives restarts:** create a tiny table, `docker compose down`, `docker compose up -d`, reconnect, `\dt` → it's still there. Then drop it.

8. **Update `README.md`** with: how to start (`up -d`), stop (`down`), reset (`down -v` — *warning: deletes all data*), and connect with psql.

9. **Commit, push, PR** (`SM-002: add PostgreSQL 18 via Docker Compose`).

## Hints

<details>
<summary>Hint 1 — the container keeps restarting</summary>

Run `docker compose logs <service>` and look at the *first* error message, not the last line. With PostgreSQL 18 the most common cause is the volume mount path.
</details>

<details>
<summary>Hint 2 — counting in-season fruits</summary>

`GROUP BY` collapses rows that share a value into one row, and `COUNT(*)` counts the rows in each group. The column you group by must appear in the `SELECT`.
</details>

<details>
<summary>Hint 3 — which service name do I use in "exec"?</summary>

It's the key under `services:` in your `compose.yaml` (e.g. `postgres`), not the image name and not necessarily the container name.
</details>

## Definition of done

- `compose.yaml` merged via PR, README updated.
- No Java tests this time; your "test" is the healthcheck turning `healthy` and the warm-up SQL file.
- PR description explains how a reviewer can try it (`docker compose up -d`, then psql command).

## Self-check before opening the PR

- [ ] I used `postgres:18` and the correct v18 volume path.
- [ ] The password is a **dev-only** value. (Real secrets never go into Git — we'll handle production in Sprint 5.)
- [ ] `docker compose down && docker compose up -d` keeps my data.
- [ ] I know the difference between `docker compose down` and `docker compose down -v`.
- [ ] My warm-up SQL file is committed and every query has a comment.
