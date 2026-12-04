# SM-029 · Performance dataset and query baseline with `EXPLAIN ANALYZE`

| Field | Value |
|---|---|
| **Task ID** | SM-029 |
| **Type** | DevOps |
| **Title** | Generate a production-sized dataset with SQL and record a performance baseline of our key queries |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-018, SM-019, SM-020 |

## User story

As the **team**, we want **a realistic, large dataset and measured numbers for our most important queries**, so that **performance work is based on evidence, not guesses**.

## Acceptance criteria

- [ ] `scripts/perf/generate-data.sql` fills an **empty, migrated** database (a separate DB called `freshcart_perf`, not your dev DB) with approximately:
  - 60 categories, **100 000** products (≈ 90% active, varied prices, stock 0–500),
  - 4 stores, **50 000** users (a handful of managers),
  - **300 000** orders spread over the last 2 years, each with 1–8 lines (≈ 1.3 M `order_items`),
  - 5 000 discounts with varied periods.
- [ ] Order lines use real product prices; **order totals equal the sum of their lines** (verify with a query).
- [ ] The script uses **set-based SQL** (`INSERT … SELECT … FROM generate_series(…)`), no loops, and finishes in a few minutes on a laptop.
- [ ] `scripts/perf/README.md` explains: create the DB, run the app once against it so Flyway migrates it (using `SPRING_DATASOURCE_URL`), run the script, run `ANALYZE`.
- [ ] `docs/performance/baseline.md` contains, for these 5 queries, the SQL, the `EXPLAIN (ANALYZE, BUFFERS)` output, the execution time, and **your interpretation in 2–4 sentences** (which node is expensive and why):
  1. product search: `q=choc` (contains, case-insensitive), active only, page 0 size 20 sorted by name;
  2. products in one category sorted by name, page 3;
  3. one user's 10 most recent orders;
  4. sales by category for one month (your SM-019 SQL);
  5. top 10 products for one month (your SM-020 SQL).
- [ ] Also record the API response time of each corresponding endpoint (e.g. with `curl -w`) against the perf DB.
- [ ] No production code changes in this ticket.

---

## Lesson

### 1. Generating data with `generate_series`

```sql
-- library example: 50 000 members
INSERT INTO members (full_name, email, joined_on)
SELECT 'Member ' || g,
       'member' || g || '@example.test',
       DATE '2020-01-01' + (g % 2000)
FROM generate_series(1, 50000) AS g;

-- 500 000 loans with random books/members/dates
INSERT INTO loans (book_id, member_id, borrowed_at)
SELECT (SELECT min(id) FROM books)   + floor(random() * 100000)::int,
       (SELECT min(id) FROM members) + floor(random() * 50000)::int,
       now() - random() * interval '730 days'
FROM generate_series(1, 500000);
```

- `generate_series(1, N)` produces N rows → one `INSERT … SELECT` inserts them all (**set-based**, fast).
- `random()` returns 0 ≤ x < 1. `floor(random() * N)::int` → 0..N-1.
- Identity ids don't always start at 1 — offset from `min(id)`.
- Fix-ups after bulk inserts with an aggregate `UPDATE … FROM`:
  ```sql
  UPDATE members m
  SET loan_count = s.cnt
  FROM (SELECT member_id, count(*) AS cnt FROM loans GROUP BY member_id) s
  WHERE s.member_id = m.id;
  ```
- After loading lots of data, run `ANALYZE;` so PostgreSQL's planner has fresh **statistics**.

### 2. Reading `EXPLAIN (ANALYZE, BUFFERS)`

`EXPLAIN` shows the **plan** PostgreSQL chose. `ANALYZE` actually **runs** it and adds real timings. `BUFFERS` shows how many pages were read (from memory "hit" or disk "read").

```
Limit  (cost=0.43..8.95 rows=10 width=40) (actual time=0.030..0.061 rows=10 loops=1)
  ->  Index Scan Backward using idx_loans_member_date on loans  (cost=…) (actual time=… rows=10 loops=1)
        Index Cond: (member_id = 42)
        Buffers: shared hit=14
Planning Time: 0.2 ms
Execution Time: 0.09 ms
```

How to read it:
- It's a **tree**; read from the **innermost/lowest** node upwards.
- `cost=start..total` — the planner's **estimate** (arbitrary units). `actual time=` — real ms **per loop**; multiply by `loops`.
- Compare **estimated `rows`** with **actual `rows`**: a big mismatch means stale/insufficient statistics and possibly a bad plan.
- Common nodes: `Seq Scan` (reads the whole table), `Index Scan` / `Index Only Scan`, `Bitmap Heap Scan`, `Nested Loop` / `Hash Join` / `Merge Join`, `Sort` (watch for `external merge Disk` = spilled to disk), `HashAggregate` / `GroupAggregate`.

A `Seq Scan` isn't automatically bad (on a tiny table it's the fastest option). A `Seq Scan` over 1.3 M rows to return 10 rows **is**.

### 3. Pointing the app at another database

Spring's "relaxed binding" lets environment variables override any property: `SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/freshcart_perf` overrides `spring.datasource.url`.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Script runs for an hour | Row-by-row loop (`DO $$ … LOOP`) or one INSERT per row. Use `INSERT … SELECT generate_series`. |
| `insert or update … violates foreign key constraint` | Random ids outside the real id range — offset from `min(id)`. |
| `violates check constraint` for quantity/price | Random values outside your CHECK ranges — that's your constraints working. Adjust the generator. |
| Plans differ wildly between runs | Forgot `ANALYZE` after loading; or cold vs warm cache (run each query 2–3 times, report the warm time). |
| Dev DB is now huge | You ran the script against `freshcart` instead of `freshcart_perf`. `\c` shows which DB you're in. |

---

## Step-by-step guide (short)

1. Branch `chore/SM-029-perf-baseline`.
2. `CREATE DATABASE freshcart_perf;` in psql. Start the app once with `SPRING_DATASOURCE_URL` pointing to it (Flyway migrates). Stop the app.
3. Write the generator table by table, smallest first; run with `\timing on`. Verify counts and the totals consistency query.
4. Capture the SQL your app runs for queries 1–3 (SQL logging with `org.hibernate.orm.jdbc.bind: trace` shows the bound values), then run `EXPLAIN (ANALYZE, BUFFERS)` on each.
5. Write `baseline.md`. Interpret each plan in your own words.
6. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — 1–8 lines per order</summary>

Join orders with `generate_series(1, 1 + floor(random()*8)::int)` using `CROSS JOIN LATERAL`, so each order gets its own random number of lines.
</details>

<details>
<summary>Hint 2 — realistic skew</summary>

Real shops have best-sellers. `power(random(), 3)` skews values toward 0 — use it to pick product ids so a few products sell a lot.
</details>

## Definition of done

Generator script, perf README and baseline document merged via PR. CI green (no code changes).

## Self-check before opening the PR

- [ ] Totals consistency query returns zero mismatches.
- [ ] Each plan has my own interpretation, not just pasted output.
