# SM-009 · Category CRUD with product counts

| Field | Value |
|---|---|
| **Task ID** | SM-009 |
| **Type** | Feature |
| **Title** | Endpoints to create, list, rename and delete categories |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-008 |

> 🧭 **Less guidance from here on.** You've built one full CRUD slice already (SM-005–SM-007). This ticket reuses the same pattern; the lesson only covers what's new: **JPQL queries** and **projections**.

## User story

As a **store manager**, I want **to manage the list of categories and see how many products each one has**, so that **I can keep the shop's structure tidy as our range changes**.

## Acceptance criteria

- [ ] `POST /api/v1/categories` `{ "name": "Frozen" }` → **201** + Location. Duplicate name (case-insensitive) → **409**.
- [ ] `GET /api/v1/categories` → **200**, a JSON **array** (no pagination — see lesson) sorted by name:
  ```json
  [ { "id": 2, "name": "Bakery", "productCount": 4 }, { "id": 1, "name": "Dairy", "productCount": 12 } ]
  ```
  `productCount` counts **active** products only, and categories with zero products show `0`.
- [ ] The list is produced by **one SQL query** (not one query per category). Verify with SQL logging.
- [ ] `GET /api/v1/categories/{id}` → 200 `{ id, name, productCount }` / 404.
- [ ] `PUT /api/v1/categories/{id}` `{ "name": "..." }` → 200; duplicate → 409; unknown → 404.
- [ ] `DELETE /api/v1/categories/{id}` → **204** if the category has **no products at all** (active or inactive); **409** with a clear message if it still has products; 404 if unknown.
- [ ] The `Uncategorised` category can't be renamed or deleted → **409**.
- [ ] Tests for every rule above (mix of slice and integration tests — your choice, but at least one of each).
- [ ] CI green.

---

## Lesson

### 1. When is it OK not to paginate?

Pagination protects you from unbounded lists. A list that is **small and bounded by the business** (a supermarket has ~20–50 categories, not millions) can be returned whole. Write that decision down in the PR so reviewers know it was deliberate.

### 2. JPQL with `@Query`

Derived method names (`existsBySku`) are great for simple lookups. For anything else, write **JPQL** — SQL-like, but you query **entities and fields**, not tables and columns:

```java
@Query("select b from Book b where b.author.id = :authorId and b.available = true")
List<Book> findAvailableByAuthor(@Param("authorId") Long authorId);
```

| SQL | JPQL |
|---|---|
| `FROM books` | `from Book b` (entity name) |
| `author_id` | `b.author.id` (follow the Java field) |
| `?` | `:namedParam` + `@Param` |

### 3. Projections: query straight into a DTO

When you only need a few columns (or an aggregate), don't load full entities. A **constructor expression** builds a record directly:

```java
public record GenreSummary(Long id, String name, long bookCount) {}

@Query("""
       select new com.example.library.genre.GenreSummary(g.id, g.name, count(b.id))
       from Genre g
       left join Book b on b.genre = g and b.available = true
       group by g.id, g.name
       order by g.name
       """)
List<GenreSummary> findAllWithBookCounts();
```

Notes:
- The record must be referenced by its **fully qualified name** inside the query string.
- `count(...)` returns a `Long` → use `long`/`Long` in the record.
- `left join … on …` with a condition (`b.available = true`) **inside the ON** keeps genres with zero matching books. Putting that condition in a `WHERE` would remove them again — a classic SQL trap you'll meet again in SM-020.
- Joining on an entity with `on` (an "ad-hoc join") works in Hibernate 6+. Alternatively you can map a `@OneToMany` from Genre to Book — not needed here.

### 4. Guarding deletes

Even if your service checks "category has products?" before deleting, the **FK constraint** is the real guarantee. A check like `productRepository.existsByCategoryId(id)` gives you a friendly 409; the FK stops data corruption if two requests race.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| App fails at startup: `Could not resolve root entity 'categories'` | JPQL uses entity names (`Category`), not table names. |
| `Cannot instantiate class … no matching constructor` | Constructor expression argument types/order don't match the record (e.g. `int` vs `Long` for `count`). |
| Categories with zero products missing from the list | Inner join, or the "active" filter is in `WHERE` instead of `ON`. |
| SQL log shows 1 + N queries for the list | You loaded categories, then called a count method for each one in a loop. |
| `500` on delete with FK violation | You didn't check for products first (and inactive products count too!). |

---

## Step-by-step guide (short)

1. Branch `feature/SM-009-category-crud`.
2. Write the JPQL projection query first and test it in isolation (an integration test that calls the repository directly is fine). ✅ Check the SQL in the log: exactly one `select`.
3. Build the endpoints following your product slice.
4. Implement the guard rules (duplicate, `Uncategorised`, non-empty delete).
5. Tests → PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — case-insensitive duplicate check</summary>

Spring Data supports `IgnoreCase` in derived queries: `existsByNameIgnoreCase(String name)`. On rename, remember the category being renamed may keep its own name with a different case ("dairy" → "Dairy").
</details>

<details>
<summary>Hint 2 — where do the "protected category" rules live?</summary>

Put the rule where the data is: the `Category` entity could expose `isProtected()` (true for `Uncategorised`), and the service turns that into a 409.
</details>

<details>
<summary>Hint 3 — one query for GET by id with count</summary>

You can reuse the list query with an extra `where c.id = :id`, or write a second projection query. Don't load all categories and filter in Java.
</details>

## Definition of done

Code + tests merged via PR, CI green, PR description mentions the "no pagination" decision.

## Self-check before opening the PR

- [ ] Exactly one SQL query for the category list (I looked at the log).
- [ ] Zero-product categories appear with `0`.
- [ ] Deleting a category with only **inactive** products is also refused.
- [ ] `Uncategorised` is protected.
