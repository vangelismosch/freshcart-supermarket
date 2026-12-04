# SM-031 · Order history with a query budget (N+1 queries)

| Field | Value |
|---|---|
| **Task ID** | SM-031 |
| **Type** | Feature |
| **Title** | `GET /api/v1/me/orders` and `GET /api/v1/me/orders/{id}` that use a fixed, small number of SQL statements |
| **Estimated difficulty** | ●●●●○ (4/5) |
| **Builds on** | SM-026, SM-030 |

## User story

As a **member**, I want **to see my past orders and open one to see what I bought**, so that **I can reorder favourites and check receipts**.

## Acceptance criteria

- [ ] `GET /api/v1/me/orders?page=0&size=10` (default size 10, max 50, newest first) → `PageResponse` of:
  ```json
  { "id": 812, "placedAt": "2026-03-14T17:02:11Z", "storeName": "FreshCart Kifisia", "itemCount": 7, "total": 43.18 }
  ```
  `itemCount` = sum of quantities.
- [ ] `GET /api/v1/me/orders/{orderId}` → the full order (same shape as the checkout response).
- [ ] The checkout response now has a `Location` header pointing to the new order.
- [ ] **Query budget:** the list endpoint runs **at most 3 SQL statements** whatever the page size (10 or 50); the detail endpoint **at most 2**. Proven by tests that count statements with Hibernate statistics.
- [ ] No Hibernate warning `HHH90003004` (in-memory pagination) appears in the logs.
- [ ] On the perf dataset (SM-029), a member with 200 orders gets page 0 (size 50) in < 100 ms.
- [ ] CI green.

---

## Lesson

### 1. The N+1 problem

You load a list (1 query), then, for each element, touch a lazy relation (N more queries):

```
SELECT * FROM loans WHERE member_id = 7 LIMIT 50;        -- 1
SELECT * FROM books WHERE id = 101;                       -- +1
SELECT * FROM books WHERE id = 205;                       -- +1
... 50 times                                              -- = 51 queries
```

Each query may take only 1 ms, but 51 round-trips add up — and with nested relations it multiplies. It's the most common JPA performance problem, and it's invisible until you look at the SQL log.

### 2. Detecting it

- `logging.level.org.hibernate.SQL: debug` and count the statements per request.
- Hibernate statistics in tests:

```java
@Autowired EntityManagerFactory emf;

Statistics stats() {
    return emf.unwrap(SessionFactory.class).getStatistics();
}

@Test
void loanListUsesAtMostTwoQueries() throws Exception {
    stats().clear();
    mockMvc.perform(get("/api/v1/me/loans?size=50").with(readerJwt())).andExpect(status().isOk());
    assertThat(stats().getPrepareStatementCount()).isLessThanOrEqualTo(2);
}
```
(Needs `spring.jpa.properties.hibernate.generate_statistics: true` in the test configuration. Only statements sent through Hibernate are counted.)

### 3. Fixes — pick the right one

| Technique | What it does | Best for |
|---|---|---|
| **DTO projection** (JPQL `select new …` or SQL) | one query returns exactly the columns you need, aggregates included | **lists / summaries** ✅ |
| `join fetch` in JPQL | loads the relation in the same query | a single entity with its relations (detail) |
| `@EntityGraph(attributePaths = {"book", "book.author"})` | same as join fetch, declared on a repository method | detail views |
| `hibernate.default_batch_fetch_size` | loads lazy relations in batches (`WHERE id IN (…)`) | a quick global mitigation |

### 4. The pagination + collection fetch trap

```java
@Query("select l from LoanBatch l join fetch l.loans where l.member.id = :id")   // collection fetch
Page<LoanBatch> findByMember(Long id, Pageable p);
```
Hibernate can't apply `LIMIT` in SQL when fetching a **collection** (rows are multiplied by children). It loads **everything** and paginates **in memory**, logging `HHH90003004: firstResult/maxResults specified with collection fetch; applying in memory`. With 10 000 orders that's a memory bomb.

Solutions: use a **projection** for the page (no collections needed for a summary!), or the two-step pattern — query a page of ids, then fetch those ids with their collections.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Statement count grows with page size | A lazy relation is touched while mapping each element. |
| `MultipleBagFetchException: cannot simultaneously fetch multiple bags` | Two `List` collections fetched in one query. Fetch one, or use `Set`, or split the queries. |
| `HHH90003004` warning | Collection fetch + pagination (see above). |
| Projection query: `Cannot instantiate class` | Constructor argument types/order mismatch (e.g. `sum(quantity)` is `Long`). |

---

## Step-by-step guide (short)

1. Branch `feature/SM-031-order-history`.
2. Write the **query-budget tests first** (they define success).
3. Implement naively (map entities in a loop) and watch the tests fail and the SQL log fill up. Screenshot/paste the log in the PR — that's your "before".
4. Fix with the techniques above. ✅ Tests green, log short.
5. Measure on the perf dataset.
6. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — the list in one query</summary>

Everything in the summary (`storeName`, `itemCount`, `total`) can come from one SQL/JPQL query with a join to stores, a join to order_items and a `GROUP BY`. The page's `count` query is the second statement.
</details>

<details>
<summary>Hint 2 — the detail</summary>

One query for the order with its store and its items (`join fetch` / entity graph).
</details>

## Definition of done

Endpoints + query-budget tests + Location header merged via PR. CI green. PR shows before/after SQL logs.

## Self-check before opening the PR

- [ ] The budget tests run with page size 50, not just 1.
- [ ] No `HHH90003004` in the test logs.
