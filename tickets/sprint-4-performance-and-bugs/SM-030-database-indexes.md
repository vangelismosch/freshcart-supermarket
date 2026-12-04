# SM-030 · Indexes for search, history and reports

| Field | Value |
|---|---|
| **Task ID** | SM-030 |
| **Type** | Refactor |
| **Title** | Add the right indexes (composite, partial, trigram) and prove the improvement with before/after plans |
| **Estimated difficulty** | ●●●●○ (4/5) |
| **Builds on** | SM-029 |

## User story

As a **member**, I want **search and my order history to respond instantly even with a big catalogue**, and as a **manager** I want **reports in seconds**, so that **FreshCart stays fast as we grow**.

## Acceptance criteria

- [ ] Migration `V8__performance_indexes.sql` adds indexes chosen from your SM-029 evidence. It must include at least:
  - a **composite** index that serves "one user's most recent orders";
  - an index that makes the **contains-search** on product name usable at scale (hint: `pg_trgm`);
  - a **partial** index for something that only concerns active products;
  - any index needed by the monthly reports' date filter.
- [ ] Every index has a one-line SQL comment explaining **which query** it serves.
- [ ] `docs/performance/indexes.md`: for each of the 5 baseline queries — before/after execution time, the new plan's key node, and **why** it improved (or why you decided **not** to index it).
- [ ] You checked **index usage** afterwards with `pg_stat_user_indexes` and noted any index that is never used.
- [ ] Query 1 (search), 2 and 3 run in **< 50 ms**; reports (4, 5) are at least **3× faster** than baseline — or the doc explains why not.
- [ ] Tests still green (migrations run in Testcontainers too).

---

## Lesson

### 1. What an index is

A **B-tree index** is a sorted copy of one or more columns with pointers to the rows — like the index at the back of a book. Instead of reading every page (`Seq Scan`), PostgreSQL walks the tree (`Index Scan`) in a few steps.

Indexes cost: disk space, slower `INSERT`/`UPDATE`/`DELETE` (each index must be updated), and the planner still decides whether to use them. **Every index needs a query that justifies it.**

### 2. Composite indexes and column order

An index on `(member_id, borrowed_at DESC)` is like a phone book sorted by last name, then first name:
- ✅ `WHERE member_id = 42 ORDER BY borrowed_at DESC LIMIT 10` — jump to 42, read 10 entries in order, done (no sort!).
- ✅ `WHERE member_id = 42` — uses the leftmost column.
- ❌ `WHERE borrowed_at > '2026-01-01'` alone — can't use it efficiently (like finding everyone named "Anna" in a last-name-sorted phone book).

Rule of thumb: **equality columns first, then the range/sort column**.

### 3. Partial and expression indexes

```sql
-- library: only available books are searched by readers
CREATE INDEX idx_books_available_title ON books (title) WHERE available;

-- an index on an expression must match the query's expression exactly
CREATE INDEX idx_members_email_lower ON members (lower(email));
-- used by:  WHERE lower(email) = lower(:email)
```

### 4. Searching "contains" text: trigram indexes

A B-tree can help `LIKE 'choc%'` (prefix) but not `LIKE '%choc%'` (contains). The `pg_trgm` extension splits text into 3-letter pieces and a **GIN** index over them supports `LIKE`/`ILIKE '%…%'`:

```sql
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX idx_books_title_trgm ON books USING gin (lower(title) gin_trgm_ops);
-- used by: WHERE lower(title) LIKE '%choc%'
```
Make sure the expression in the index matches what Hibernate generates (check the SQL log!). Very short search strings (1–2 chars) can't benefit much — your API already requires ≥ 2.

(Creating an extension needs sufficient DB privileges; your Docker DB user has them. Managed cloud databases usually allow `pg_trgm` too — check in Sprint 5.)

### 5. Covering indexes (optional)

`CREATE INDEX … ON order_items (product_id) INCLUDE (quantity, line_total);` lets PostgreSQL answer some queries from the index alone (`Index Only Scan`).

### 6. Locking note for production

`CREATE INDEX` blocks writes to the table while building. On big production tables you'd use `CREATE INDEX CONCURRENTLY`, which **cannot run inside a transaction** — Flyway runs migrations in transactions by default (a per-script setting can turn that off). For this project a normal `CREATE INDEX` is fine; mention the trade-off in your doc.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Index exists but plan still shows `Seq Scan` | Expression mismatch (`lower(name)` vs `name`), wrong column order, query returns a large share of the table (seq scan is genuinely cheaper), or stale stats (`ANALYZE`). |
| `operator class "gin_trgm_ops" does not exist` | Extension not created (in this DB!). |
| Writes got slower | Too many indexes on a hot table. Drop the ones `pg_stat_user_indexes` shows as unused. |
| Search uses the index in psql but not from the app | Hibernate's generated SQL differs from what you typed (e.g. `escape '\'`, or `upper()`); copy the exact SQL from the log. |

---

## Step-by-step guide (short)

1. Branch `refactor/SM-030-indexes`.
2. For each slow query: hypothesise an index → create it **manually** in `freshcart_perf` → `EXPLAIN ANALYZE` → keep or `DROP INDEX`. Only winners go into V8.
3. Write V8 with comments. Re-run the whole baseline.
4. `SELECT relname, indexrelname, idx_scan FROM pg_stat_user_indexes ORDER BY idx_scan;` after exercising the endpoints.
5. Write `indexes.md`. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — report queries</summary>

Reports filter `orders` by date and then join `order_items`. Which side drives the join after filtering? Look at which node dominates the time before deciding.
</details>

<details>
<summary>Hint 2 — category listing</summary>

"Active products in category X sorted by name" — equality, equality-ish (a partial condition), then sort column…
</details>

## Definition of done

V8 + documentation merged via PR. CI green.

## Self-check before opening the PR

- [ ] Every index in V8 has evidence in `indexes.md`.
- [ ] I tried at least one index that **didn't** help and documented it.
