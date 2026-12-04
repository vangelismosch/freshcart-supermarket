# 🛒 FreshCart — Ticket Board

Backend API for a supermarket chain, built ticket by ticket like a real junior backend job.
**42 tickets in 6 sprints**, all unlocked. Work through them **in order**, at your own pace, and tick them off below.

> **Stack:** Java 25 · Spring Boot 4.x (Maven Wrapper) · PostgreSQL 18 · Flyway · JUnit/Mockito/AssertJ · Testcontainers · Docker · GitHub Actions · Postman

---

## 📋 Progress board

Tick a box when the ticket's **Definition of Done** is met (merged PR, CI green).

### Sprint 0 — Setup · *~1 week*
- [ ] [SM-001 · Finish the skeleton: first endpoint, first test, first PR](sprint-0-setup/SM-001-finish-skeleton-first-endpoint.md) ●○○○○
- [ ] [SM-002 · Run PostgreSQL locally with Docker Compose](sprint-0-setup/SM-002-postgresql-with-docker-compose.md) ●○○○○
- [ ] [SM-003 · Connect Spring Boot to PostgreSQL and add Flyway](sprint-0-setup/SM-003-connect-spring-to-postgres-with-flyway.md) ●●○○○
- [ ] [SM-004 · First GitHub Actions CI pipeline](sprint-0-setup/SM-004-first-github-actions-ci.md) ●●○○○

### Sprint 1 — Basic CRUD + schema design · *~2–3 weeks*
- [ ] [SM-005 · Create a product](sprint-1-crud-and-schema/SM-005-create-product.md) ●●○○○
- [ ] [SM-006 · Get one product and list products (pagination)](sprint-1-crud-and-schema/SM-006-get-and-list-products.md) ●●○○○
- [ ] [SM-007 · Update and deactivate a product](sprint-1-crud-and-schema/SM-007-update-and-deactivate-product.md) ●●○○○
- [ ] [SM-008 · Categories: schema design and your first relationship](sprint-1-crud-and-schema/SM-008-categories-schema-and-relationship.md) ●●●○○
- [ ] [SM-009 · Category CRUD with product counts](sprint-1-crud-and-schema/SM-009-category-crud.md) ●●○○○
- [ ] [SM-010 · Consistent error responses with Problem Details](sprint-1-crud-and-schema/SM-010-global-error-handling-problem-details.md) ●●○○○
- [ ] [SM-011 · Schema design: users, carts, cart items, discounts](sprint-1-crud-and-schema/SM-011-schema-design-users-carts-discounts.md) ●●●○○
- [ ] [SM-012 · Dev profile, seed data and a Postman collection](sprint-1-crud-and-schema/SM-012-dev-profile-seed-data-and-postman.md) ●●○○○

### Sprint 2 — Business logic, validation, SQL · *~3 weeks*
- [ ] [SM-013 · Request validation with Bean Validation](sprint-2-business-logic-and-sql/SM-013-request-validation.md) ●●○○○
- [ ] [SM-014 · Product search with filters, sorting and paging](sprint-2-business-logic-and-sql/SM-014-product-search-filters.md) ●●●○○
- [ ] [SM-015 · Shopping cart](sprint-2-business-logic-and-sql/SM-015-shopping-cart.md) ●●●○○
- [ ] [SM-016 · Discounts and the price calculator](sprint-2-business-logic-and-sql/SM-016-discounts-and-price-calculator.md) ●●●○○
- [ ] [SM-017 · Cart totals with discounts and member prices](sprint-2-business-logic-and-sql/SM-017-cart-pricing-with-discounts.md) ●●●○○
- [ ] [SM-018 · Checkout: orders and stock](sprint-2-business-logic-and-sql/SM-018-checkout-orders-and-stock.md) ●●●●○
- [ ] [SM-019 · Sales-by-category report with raw SQL](sprint-2-business-logic-and-sql/SM-019-report-sales-by-category-raw-sql.md) ●●●○○
- [ ] [SM-020 · Top products, unsold products, sales by store](sprint-2-business-logic-and-sql/SM-020-reports-top-products-unsold-by-store.md) ●●●●○

### Sprint 3 — Authentication, permissions, testing · *~3 weeks*
- [ ] [SM-021 · Unit tests with Mockito and AssertJ](sprint-3-auth-security-testing/SM-021-unit-tests-with-mockito.md) ●●○○○
- [ ] [SM-022 · Integration tests with Testcontainers](sprint-3-auth-security-testing/SM-022-integration-tests-with-testcontainers.md) ●●●○○
- [ ] [SM-023 · Spring Security basics: registration and passwords](sprint-3-auth-security-testing/SM-023-spring-security-registration-passwords.md) ●●●○○
- [ ] [SM-024 · Login with JWT access tokens](sprint-3-auth-security-testing/SM-024-jwt-login.md) ●●●●○
- [ ] [SM-025 · Role-based permissions](sprint-3-auth-security-testing/SM-025-role-based-permissions.md) ●●●○○
- [ ] [SM-026 · `/me/cart` and `/me/checkout`](sprint-3-auth-security-testing/SM-026-me-endpoints-for-cart-and-checkout.md) ●●●○○
- [ ] [SM-027 · Security tests: the full access matrix](sprint-3-auth-security-testing/SM-027-security-tests-access-matrix.md) ●●●○○
- [ ] [SM-028 · End-to-end checkout test and coverage gate](sprint-3-auth-security-testing/SM-028-end-to-end-checkout-test-and-coverage-gate.md) ●●●○○

### Sprint 4 — Performance & bugs · *~2–3 weeks*
- [ ] [SM-029 · Performance dataset and `EXPLAIN ANALYZE` baseline](sprint-4-performance-and-bugs/SM-029-performance-dataset-and-explain-analyze.md) ●●●○○
- [ ] [SM-030 · Indexes for search, history and reports](sprint-4-performance-and-bugs/SM-030-database-indexes.md) ●●●●○
- [ ] [SM-031 · Order history with a query budget (N+1)](sprint-4-performance-and-bugs/SM-031-order-history-and-n-plus-one.md) ●●●●○
- [ ] [SM-032 · 🐞 "Browse all products" is slow with bigger pages](sprint-4-performance-and-bugs/SM-032-bug-product-browsing-slow-large-pages.md) ●●●○○
- [ ] [SM-033 · 🐞 "Something went wrong" when adding to cart (sometimes)](sprint-4-performance-and-bugs/SM-033-bug-add-to-cart-random-error.md) ●●●●○
- [ ] [SM-034 · 🐞 More units sold than we had in stock](sprint-4-performance-and-bugs/SM-034-bug-oversold-stock-flash-sale.md) ●●●●●
- [ ] [SM-035 · 🐞 Monthly report doesn't match the stores' numbers](sprint-4-performance-and-bugs/SM-035-bug-monthly-report-wrong-orders.md) ●●●○○
- [ ] [SM-036 · 🐞 A member could open another member's order](sprint-4-performance-and-bugs/SM-036-bug-member-sees-another-members-order.md) ●●●○○

### Sprint 5 — Deployment, logging, documentation · *~2 weeks*
- [ ] [SM-037 · Dockerize the application](sprint-5-deployment-logging-docs/SM-037-dockerize-the-application.md) ●●●○○
- [ ] [SM-038 · Production configuration and health probes](sprint-5-deployment-logging-docs/SM-038-production-configuration-and-health-probes.md) ●●●○○
- [ ] [SM-039 · Structured logging and request IDs](sprint-5-deployment-logging-docs/SM-039-structured-logging-and-request-ids.md) ●●●○○
- [ ] [SM-040 · API documentation with OpenAPI](sprint-5-deployment-logging-docs/SM-040-openapi-documentation.md) ●●○○○
- [ ] [SM-041 · Continuous delivery: publish and deploy](sprint-5-deployment-logging-docs/SM-041-continuous-delivery-and-deployment.md) ●●●●○
- [ ] [SM-042 · README, ADRs and the v1.0.0 release](sprint-5-deployment-logging-docs/SM-042-readme-adrs-and-v1-release.md) ●●○○○

*Time estimates assume ~20 h/week; total ≈ 14 weeks. They're a guide, not a deadline — understanding beats speed.*

---

## 🧭 How to use these tickets

1. **Read the whole ticket first** — user story, acceptance criteria, lesson — before touching code.
2. **Study the worked example.** Examples use a different app (a library, "BookNook") on purpose: you learn the *pattern*, then apply it to FreshCart yourself.
3. **Follow the step-by-step guide**, running each ✅ check. If a check fails, stop and fix it before moving on.
4. **Stuck?** Open the hints *one at a time*. Still stuck → ask your mentor (paste the full error message and what you tried).
5. **Before opening the PR**, go through the ticket's self-check list.
6. Tick the box on this board and move on.

**Guidance fades on purpose:** Sprint 0–1 tickets hold your hand; from SM-009 on the lessons get shorter; Sprint 4 bug tickets describe **only symptoms**, exactly like real bug reports.

---

## 🧩 Conventions (all tickets)

**Placeholders**
- Base package: `com.yourname.freshcart` → replace `yourname` with your real package name.
- Commands are written for macOS (`./mvnw`, `curl`). On **Windows PowerShell** use `.\mvnw.cmd` and `curl.exe`; quote `-D…` arguments (`"-Dspring-boot.run.profiles=dev"`).

**Git workflow** (one branch + one PR per ticket)

| Thing | Convention | Example |
|---|---|---|
| Branch | `feature/…`, `bugfix/…`, `refactor/…`, `test/…`, `chore/…`, `docs/…` + `SM-xxx-short-name` | `feature/SM-005-create-product` |
| Commit | `SM-xxx: imperative summary` | `SM-005: add Product entity and repository` |
| PR title | `SM-xxx: <ticket title>` | `SM-005: Create a product` |
| Merge | squash merge into `main`, delete the branch | |

```bash
git checkout main && git pull
git checkout -b feature/SM-xxx-short-name
# ...work, small commits...
./mvnw verify
git push -u origin feature/SM-xxx-short-name   # then open the PR on GitHub
```

**API conventions:** prefix `/api/v1`; JSON; money as `BigDecimal` with 2 decimals; timestamps as ISO-8601 UTC (`2026-03-14T17:02:11Z`); errors as Problem Details (`application/problem+json`, from SM-010).

**Database conventions:** schema changes **only** via Flyway (`V<n>__description.sql`, never edit an applied migration); snake_case names; `BIGINT GENERATED ALWAYS AS IDENTITY` ids; `NUMERIC(…,2)` for money; `TIMESTAMPTZ` for moments; every FK column indexed.

**Spring Boot 4 reminders:** the web starter is `spring-boot-starter-webmvc`; every starter has a matching `-test` starter (e.g. `spring-boot-starter-webmvc-test` for `@WebMvcTest`); Flyway needs `spring-boot-starter-flyway`; `@MockBean` is gone → `@MockitoBean`.

---

## ✅ Definition of Done (every ticket)

- Code **and tests** written; `./mvnw verify` green locally.
- PR opened with the template filled in (what, why, how to test, screenshots/logs if useful).
- CI green (from SM-004 on).
- Ticket's self-check list completed.
- Merged into `main`; box ticked above.

---

## 🗺️ FreshCart at a glance

| User | Can… |
|---|---|
| **Anonymous visitor** | browse/search products and categories, register, log in |
| **Member** | everything above + member prices, cart, checkout, order history |
| **Manager** | manage products, categories, stock, discounts; view reports |

Core tables you'll build: `stores`, `categories`, `products`, `users`, `carts`, `cart_items`, `discounts`, `orders`, `order_items`.

Difficulty legend: ●○○○○ guided warm-up → ●●●●● hard, little guidance.
