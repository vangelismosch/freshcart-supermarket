# SM-019 · Sales-by-category report with raw SQL (`JdbcClient`)

| Field | Value |
|---|---|
| **Task ID** | SM-019 |
| **Type** | Feature |
| **Title** | `GET /api/v1/reports/sales-by-category` using hand-written SQL with JOIN + GROUP BY |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-018 |

## User story

As a **store manager**, I want **to see revenue, units and number of orders per category for a date range**, so that **I know which departments drive our sales**.

## Acceptance criteria

- [ ] `GET /api/v1/reports/sales-by-category?from=2026-03-01&to=2026-03-31` → **200**:
  ```json
  [
    { "categoryId": 1, "categoryName": "Dairy",  "orderCount": 41, "unitsSold": 133, "revenue": 402.75 },
    { "categoryId": 2, "categoryName": "Bakery", "orderCount": 30, "unitsSold": 75,  "revenue": 188.10 }
  ]
  ```
- [ ] `from` and `to` are **calendar dates** (ISO `yyyy-MM-dd`), **both inclusive**. Both required.
- [ ] `orderCount` = number of **distinct orders** containing at least one product of that category. `unitsSold` = sum of quantities. `revenue` = sum of order-line totals (what customers actually paid).
- [ ] Only categories with sales in the range appear. Sorted by `revenue` descending, then `categoryName`.
- [ ] `from > to` → 400; a range longer than 366 days → 400.
- [ ] The query is written in **SQL** in a `ReportRepository` class using **`JdbcClient`**, with **named parameters** (no string concatenation of values).
- [ ] The category name in the report is the **current** category name (join through `products` to `categories`).
- [ ] Integration test with a **fixed fixture** loaded via `@Sql`, asserting the **exact** numbers for a known range.
- [ ] CI green.

---

## Lesson

### 1. Why raw SQL here?

JPA shines for "load an object, change it, save it". **Reports** are different: many rows in, a few aggregated numbers out. Plain SQL is clearer, faster and easier to tune, and you can paste it into psql to debug. Many teams use both side by side — the right tool per job.

### 2. Aggregates and `GROUP BY` — how to think about it

```
order_items (after JOINs and WHERE)            GROUP BY category
┌─────────┬──────────┬─────┬────────┐         ┌──────────┬────────┬───────┬─────────┐
│order_id │ category │ qty │ line   │         │ category │ orders │ units │ revenue │
├─────────┼──────────┼─────┼────────┤   ──▶   ├──────────┼────────┼───────┼─────────┤
│ 10      │ Dairy    │ 2   │ 2.58   │         │ Dairy    │ 2      │ 3     │ 3.87    │
│ 10      │ Bakery   │ 1   │ 2.10   │         │ Bakery   │ 1      │ 1     │ 2.10    │
│ 11      │ Dairy    │ 1   │ 1.29   │         └──────────┴────────┴───────┴─────────┘
└─────────┴──────────┴─────┴────────┘
```
- `COUNT(*)` counts rows; `COUNT(DISTINCT order_id)` counts different orders. (Order 10 has two Dairy lines? still **one** order.)
- Every non-aggregated column in `SELECT` must be in `GROUP BY`.
- Order of evaluation: `FROM/JOIN → WHERE → GROUP BY → HAVING → SELECT → ORDER BY`.

### 3. `JdbcClient`

```java
// library: loans per branch in a date range
@Repository
public class LibraryReportRepository {

    private final JdbcClient jdbc;

    public LibraryReportRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    public List<LoansPerBranchRow> loansPerBranch(Instant fromInclusive, Instant toExclusive) {
        return jdbc.sql("""
                SELECT b.id               AS branch_id,
                       b.name             AS branch_name,
                       COUNT(*)           AS loan_count,
                       COUNT(DISTINCT l.member_id) AS distinct_members
                FROM loans l
                JOIN branches b ON b.id = l.branch_id
                WHERE l.borrowed_at >= :from
                  AND l.borrowed_at <  :to
                GROUP BY b.id, b.name
                ORDER BY loan_count DESC, b.name
                """)
            .param("from", Timestamp.from(fromInclusive))
            .param("to", Timestamp.from(toExclusive))
            .query(LoansPerBranchRow.class)   // maps branch_id → branchId etc.
            .list();
    }
}

public record LoansPerBranchRow(long branchId, String branchName, long loanCount, long distinctMembers) {}
```
- Text blocks (`"""`) keep SQL readable.
- `:from` named parameters are **bound**, never concatenated — that's what prevents **SQL injection**.
- `.query(SomeRecord.class)` maps columns to record components; snake_case column aliases are matched to camelCase names. If mapping gets tricky, use a lambda row mapper: `.query((rs, rowNum) -> new Row(rs.getLong("branch_id"), …))`.

### 4. SQL injection in one picture

```java
// ❌ NEVER
"... WHERE name = '" + userInput + "'"        // userInput = "x' OR '1'='1"  → returns everything
// ✅ ALWAYS
"... WHERE name = :name"  + .param("name", userInput)
```

### 5. Test fixtures with `@Sql`

```java
@SpringBootTest
@Sql(scripts = "/fixtures/library-loans.sql")          // runs before each test method
@Sql(scripts = "/fixtures/cleanup.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class LibraryReportRepositoryTest { ... }
```
A fixture is a small, hand-made dataset where **you know the right answer** in advance. Compute the expected numbers by hand (on paper!) before running the test.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `column "c.name" must appear in the GROUP BY clause or be used in an aggregate function` | Selected a column that isn't grouped. |
| `orderCount` too high | `COUNT(*)` instead of `COUNT(DISTINCT o.id)`. |
| Mapping error: `No property found for column 'revenue'` / wrong values | Column alias doesn't match a record component, or type mismatch (`int` for a `bigint` count). |
| `operator does not exist: timestamp with time zone >= character varying` | Passed a `String` where a timestamp was expected. Bind a proper date/time type. |
| Report includes lines from other dates | `WHERE` filters the wrong table's timestamp. |

---

## Step-by-step guide (short)

1. Branch `feature/SM-019-sales-by-category`.
2. **Write and run the SQL in psql first** against your dev data. Iterate until the numbers make sense. Save it in `docs/sql-practice/SM-019.sql`.
3. Create the fixture `src/test/resources/fixtures/sales-fixture.sql`: 2–3 categories, a few products, 4–5 orders on **different dates** (some outside the range). Write the expected result **by hand** in a comment at the top of the file.
4. `ReportRepository` + `ReportService` (date validation, convert dates to the right parameters) + controller.
5. Test: assert exact numbers.
6. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — the JOIN chain</summary>

`order_items → orders` (for the date), `order_items → products → categories` (for the category).
</details>

<details>
<summary>Hint 2 — binding dates</summary>

The request has `LocalDate`s but `placed_at` is a `TIMESTAMPTZ`. Decide how a calendar day becomes a range of instants. Write your decision in the PR description.
</details>

<details>
<summary>Hint 3 — fixture orders need users and stores</summary>

Insert one user and one store at the top of the fixture and reference them with subqueries, e.g. `(SELECT id FROM users WHERE email = 'fixture@test.local')`.
</details>

## Definition of done

Report endpoint, SQL repository, fixture-based test, SQL practice file — merged via PR. CI green.

## Self-check before opening the PR

- [ ] I computed the expected fixture result by hand **before** running the test.
- [ ] No value is concatenated into the SQL string.
- [ ] I ran the exact SQL in psql and it matches the API output.
