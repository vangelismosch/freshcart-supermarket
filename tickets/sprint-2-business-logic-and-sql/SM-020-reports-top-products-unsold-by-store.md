# SM-020 · More reports: top products, unsold products, sales by store

| Field | Value |
|---|---|
| **Task ID** | SM-020 |
| **Type** | Feature |
| **Title** | Three raw-SQL reports using window functions, LEFT JOIN/NOT EXISTS and HAVING |
| **Estimated difficulty** | ●●●●○ (4/5) |
| **Builds on** | SM-019 |

> 🧭 Less guidance: you know the JdbcClient + fixture pattern now. The lesson focuses on new SQL.

## User story

As a **store manager**, I want **to see our best sellers, the products nobody buys, and how each store performs**, so that **I can decide what to promote, what to delist and where to focus**.

## Acceptance criteria

All take `from`/`to` dates (inclusive, same rules as SM-019).

- [ ] `GET /api/v1/reports/top-products?from&to&limit=10` (`limit` 1–50, default 10):
  `[{ "rank": 1, "productId", "sku", "name", "unitsSold", "revenue" }]` ranked by revenue. Products with **equal revenue share the same rank** (1, 2, 2, 4). Uses a **window function**.
- [ ] `GET /api/v1/reports/unsold-products?from&to` → **active** products with **no** sales in the range: `[{ "productId", "sku", "name", "categoryName", "stockQuantity" }]`, sorted by stock descending (lots of stock + no sales = a problem). A product sold *outside* the range counts as unsold *inside* it.
- [ ] `GET /api/v1/reports/sales-by-store?from&to&minRevenue=0` → `[{ "storeId", "storeName", "orderCount", "revenue", "averageOrderValue" }]`, only stores whose revenue is **at least** `minRevenue`; `averageOrderValue` rounded to 2 decimals. Uses **`HAVING`**.
- [ ] One fixture can serve all three tests, with expected results computed by hand in comments.
- [ ] `docs/sql-practice/SM-020.sql`: for the unsold report, write **both** a `LEFT JOIN … IS NULL` and a `NOT EXISTS` version, and show (with a fixture example) the **wrong** version where the date condition is in `WHERE` instead of `ON`.
- [ ] CI green.

---

## Lesson

### 1. `WHERE` vs `HAVING`

- `WHERE` filters **rows before** grouping.
- `HAVING` filters **groups after** aggregation (so it can use `SUM`, `COUNT`, …).

```sql
-- library: members who borrowed more than 5 books this year
SELECT member_id, COUNT(*) AS loans
FROM loans
WHERE borrowed_at >= '2026-01-01'          -- rows
GROUP BY member_id
HAVING COUNT(*) > 5;                       -- groups
```

### 2. The LEFT JOIN + filter trap

"Books **not** borrowed in March":
```sql
-- ❌ WRONG: the WHERE on l.* removes the NULL rows that LEFT JOIN produced
SELECT b.title
FROM books b
LEFT JOIN loans l ON l.book_id = b.id
WHERE l.borrowed_at >= '2026-03-01' AND l.borrowed_at < '2026-04-01'
  AND l.id IS NULL;                     -- always empty!

-- ✅ RIGHT: put conditions about the optional side INSIDE the ON
SELECT b.title
FROM books b
LEFT JOIN loans l ON l.book_id = b.id
                 AND l.borrowed_at >= '2026-03-01' AND l.borrowed_at < '2026-04-01'
WHERE l.id IS NULL;

-- ✅ ALSO RIGHT and often clearer: NOT EXISTS
SELECT b.title
FROM books b
WHERE NOT EXISTS (
    SELECT 1 FROM loans l
    WHERE l.book_id = b.id
      AND l.borrowed_at >= '2026-03-01' AND l.borrowed_at < '2026-04-01');
```

### 3. Window functions: aggregates that **keep** the rows

`GROUP BY` collapses rows. A **window function** computes across rows but keeps each row:

```sql
-- library: rank books by number of loans
WITH loan_counts AS (                       -- CTE: a named sub-result
    SELECT book_id, COUNT(*) AS loans
    FROM loans
    GROUP BY book_id
)
SELECT RANK()       OVER (ORDER BY loans DESC) AS rank,        -- 1,2,2,4
       DENSE_RANK() OVER (ORDER BY loans DESC) AS dense_rank,  -- 1,2,2,3
       ROW_NUMBER() OVER (ORDER BY loans DESC) AS row_num,     -- 1,2,3,4
       book_id, loans
FROM loan_counts
ORDER BY rank
LIMIT 10;
```
- `WITH … AS (…)` (a **CTE**) makes multi-step queries readable — like extracting a variable.
- Careful with `LIMIT` and ties: `LIMIT 10` may cut a tie group in half. Decide whether that's acceptable (it is for this ticket) — or filter `WHERE rank <= 10` in an outer query.

### 4. Averages and rounding in SQL

`ROUND(SUM(total) / COUNT(*), 2)` — or `ROUND(AVG(total), 2)`. `AVG` over `NUMERIC` returns `NUMERIC` (good for money).

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `column "revenue" does not exist` in `HAVING revenue > …` | In PostgreSQL, `HAVING` can't use `SELECT` aliases. Repeat the expression: `HAVING SUM(…) >= :min`. |
| `window functions are not allowed in WHERE` | Filter on a window result in an **outer** query or CTE. |
| Unsold report is empty | The date filter is in `WHERE` instead of `ON` (see lesson). |
| Unsold report includes inactive products | Forgot `p.active = true`. |
| Ranks 1,2,3 for tied revenue | Used `ROW_NUMBER` instead of `RANK`. |

---

## Step-by-step guide (short)

1. Branch `feature/SM-020-more-reports`.
2. For each report: SQL in psql first → fixture expectation by hand → repository method → endpoint → test.
3. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — rank on top of an aggregate</summary>

Aggregate revenue per product in a CTE, then apply `RANK() OVER (ORDER BY revenue DESC)` in the outer `SELECT`.
</details>

<details>
<summary>Hint 2 — testing ties</summary>

Make two fixture products with exactly the same revenue. That's the only way to prove ranks are shared.
</details>

## Definition of done

Three reports + tests + SQL practice merged via PR. CI green.

## Self-check before opening the PR

- [ ] My fixture contains a tie, a product sold only outside the range, and a store below `minRevenue`.
- [ ] I can explain WHERE vs HAVING and the LEFT JOIN trap to someone else.
