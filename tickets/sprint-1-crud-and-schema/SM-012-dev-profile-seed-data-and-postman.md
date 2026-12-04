# SM-012 · Dev profile, seed data and a shared Postman collection

| Field | Value |
|---|---|
| **Task ID** | SM-012 |
| **Type** | DevOps |
| **Title** | Add a `dev` Spring profile that loads realistic sample data, and commit a Postman collection for the whole API |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-009, SM-011 |

## User story

As a **developer (or reviewer) trying the API locally**, I want **realistic sample data and ready-made requests**, so that **I can test any feature in seconds instead of creating data by hand every time**.

## Acceptance criteria

- [ ] A file `application-dev.yaml` contains settings that only make sense locally (e.g. SQL logging, `show-details: always` for health). `application.yaml` keeps only settings valid **everywhere**.
- [ ] Running with the `dev` profile is documented in the README for macOS and Windows.
- [ ] A bean annotated `@Profile("dev")` runs **after startup** and executes `src/main/resources/dev/seed.sql`, but **only if the `products` table is empty** (so restarting doesn't duplicate data).
- [ ] `seed.sql` creates at least: 30 products spread over all categories (with realistic names, SKUs, prices, units), 2 managers, 5 members, 1 cart with 3 items, 3 discounts (one product discount, one category discount, one members-only).
- [ ] Without the `dev` profile (e.g. in tests and CI) **no** seed data is loaded.
- [ ] `postman/FreshCart.postman_collection.json` contains a folder per resource (Ping, Products, Categories) with every endpoint built so far, using a `{{baseUrl}}` variable. `postman/local.postman_environment.json` defines `baseUrl = http://localhost:8080`.
- [ ] At least the "create product" request has a Postman **test script** that checks status 201 and **saves the new id** into a variable used by "get product".
- [ ] Tests: a test proving the seeder bean **does not exist** without the dev profile.
- [ ] CI green.

---

## Lesson

### 1. Spring profiles

A **profile** is a named set of configuration that is switched on at runtime.

```
application.yaml          ← always loaded
application-dev.yaml      ← loaded only when profile "dev" is active (overrides matching keys)
application-prod.yaml     ← Sprint 5
```

Activate a profile:
| Where | How |
|---|---|
| Maven run (macOS) | `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` |
| Maven run (Windows PowerShell) | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"` (quotes matter in PowerShell) |
| Environment variable | `SPRING_PROFILES_ACTIVE=dev` |
| VS Code launch config | `"env": { "SPRING_PROFILES_ACTIVE": "dev" }` or `"args": "--spring.profiles.active=dev"` |

The startup log tells you: `The following 1 profile is active: "dev"`.

### 2. `@Profile` on beans

`@Profile("dev")` on a `@Component` (or `@Bean` method) means "only create this bean when `dev` is active". Perfect for dev-only helpers.

### 3. Running code at startup: `ApplicationRunner`

A bean implementing `ApplicationRunner` has its `run(...)` method called **once, after the application context is ready** (so Flyway has already migrated).

### 4. Why not put seed data in a Flyway migration?

Flyway migrations run in **every** environment, including production. Sample data must never reach production. Flyway can be configured with extra locations per profile, but then a DB that was started once with `dev` and later without it will fail Flyway's validation ("applied migration not resolved locally"). A dev-only runner avoids that trap.

### 5. Making seed SQL idempotent

"Idempotent" again: running it twice must not break. Two tools:
- Check first ("only if products is empty").
- `INSERT … ON CONFLICT DO NOTHING` — skip rows that would violate a unique constraint.
- Use **subqueries** instead of hard-coded ids: `(SELECT id FROM categories WHERE name = 'Dairy')`.

### 6. Postman collections, environments and test scripts

- **Collection** = a folder of saved requests. Export as JSON and commit it, so the whole team shares it.
- **Environment** = variables such as `baseUrl`. Switch between `local` and (later) `production`.
- **Scripts** (the "Scripts → Post-response" tab) run JavaScript after a response:

```javascript
// library example: after "Create book"
pm.test("status is 201", () => pm.response.to.have.status(201));
const body = pm.response.json();
pm.collectionVariables.set("bookId", body.id);   // use {{bookId}} in the next request
```

### Worked example (library seeder)

```java
@Component
@Profile("dev")
class DevDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);
    private final JdbcClient jdbc;
    private final DataSource dataSource;

    DevDataSeeder(JdbcClient jdbc, DataSource dataSource) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer books = jdbc.sql("SELECT count(*) FROM books").query(Integer.class).single();
        if (books > 0) {
            log.info("Dev seed skipped: books table already has data");
            return;
        }
        var populator = new ResourceDatabasePopulator(new ClassPathResource("dev/seed.sql"));
        populator.execute(dataSource);
        log.info("Dev seed data loaded");
    }
}
```

Test that it is **not** active by default:
```java
@SpringBootTest
class DevDataSeederProfileTest {
    @Autowired ApplicationContext context;

    @Test
    void seederIsNotCreatedWithoutDevProfile() {
        assertThat(context.getBeansOfType(DevDataSeeder.class)).isEmpty();
    }
}
```

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Log says `No active profile set, falling back to 1 default profile: "default"` | The profile flag didn't reach Spring. In PowerShell, quote the `-D…` argument. |
| `application-dev.yaml` settings ignored | File name typo (`application_dev.yaml`), or it's not in `src/main/resources`. |
| Seeder fails: `null value in column "created_at"` | Raw SQL doesn't get Hibernate's `@CreationTimestamp`. Provide `now()` in the INSERT (or give the column `DEFAULT now()` in a new migration). |
| Seed fails after you changed the schema | Your seed file is code too — keep it in sync when migrations change. |
| Tests behave differently locally vs CI | Locally your DB contains seed data, CI's is empty. **Tests must never depend on seed data** — create what they need. (Sprint 3 gives tests their own throw-away database.) |

---

## Step-by-step guide (short)

1. Branch `chore/SM-012-dev-profile-seed-postman`.
2. Split config into `application.yaml` / `application-dev.yaml`. Run with and without `dev` and compare the logs.
3. Write `dev/seed.sql` and the seeder. ✅ Start with `dev`: log says "loaded"; restart: "skipped". In psql: `SELECT c.name, count(*) FROM products p JOIN categories c ON c.id = p.category_id GROUP BY c.name;`
4. Build the Postman collection + environment, add test scripts, export both into `postman/`.
5. Write the profile test.
6. **Git corner — `git stash`:** while working, switch to `main` to check something without committing half-done work:
   ```bash
   git stash push -m "wip seed data"
   git checkout main   # look around
   git checkout -      # back to your branch
   git stash pop
   ```
7. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — realistic SKUs</summary>

Pick a pattern and stick to it, e.g. `CAT-PRODUCT-SIZE` → `BAK-SOURDOUGH-800G`, `BEV-COLA-330ML`. It makes test data readable.
</details>

<details>
<summary>Hint 2 — discounts relative to "now"</summary>

Use `now() - interval '1 day'` and `now() + interval '30 days'` so the seed discounts are active whenever you load them.
</details>

## Definition of done

Profile config, seeder, seed SQL, Postman files and test merged via PR. CI green. README explains how to run with `dev` and import the Postman files.

## Self-check before opening the PR

- [ ] Starting twice with `dev` doesn't duplicate data.
- [ ] Nothing dev-only is in `application.yaml`.
- [ ] My Postman "create → get" chain works with one click each.
