# SM-014 · Product search with filters, sorting and paging

| Field | Value |
|---|---|
| **Task ID** | SM-014 |
| **Type** | Feature |
| **Title** | Extend `GET /api/v1/products` with text search, category and price filters, and safe sorting |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-006, SM-008, SM-013 |

## User story

As a **member**, I want **to search products by name, filter by category and price range, and sort the results**, so that **I find "cheapest oat milk" in seconds**.

## Acceptance criteria

- [ ] `GET /api/v1/products` accepts these optional query parameters (all combinable):

  | param | meaning |
  |---|---|
  | `q` | case-insensitive "contains" match on **name or SKU**; if present, min 2 characters (else 400) |
  | `categoryId` | only products in this category |
  | `minPrice`, `maxPrice` | inclusive price range; if both given, `minPrice <= maxPrice` (else 400) |
  | `includeInactive` | default `false`: only `active = true` products are returned. *(Sprint 3 restricts `true` to managers.)* |
  | `page`, `size`, `sort` | as in SM-006 |

- [ ] Sorting is allowed only by `name`, `price`, `createdAt`. Any other sort property → **400** Problem Detail listing the allowed values (no more 500 `PropertyReferenceException`).
- [ ] Characters `%` and `_` in `q` are treated as **literal characters**, not wildcards (searching `50%` finds "50% cocoa", not everything).
- [ ] No filters → behaves exactly like before (active products, paged).
- [ ] Tests (integration, real DB) for: each filter alone, all combined, empty result, invalid sort, invalid price range, short `q`, `%` in `q`.
- [ ] `docs/sql-practice/SM-014.sql` contains the SQL you *think* Hibernate generates for a combined search, next to the SQL it actually generated (copy from the log). Note any differences.
- [ ] CI green.

---

## Lesson

### 1. Dynamic queries: the problem

With 4 optional filters there are 16 combinations. You can't write 16 repository methods. Options:

| Approach | How | Good for |
|---|---|---|
| JPQL with "optional" conditions | `where (:categoryId is null or p.category.id = :categoryId) and …` | 2–3 simple filters |
| **Specifications** (JPA Criteria API) | build small predicate objects and combine only the ones you need | many optional filters ✅ |
| Native SQL built by hand | `StringBuilder` + parameters | reports (SM-019), not CRUD searches |

The JPQL trick is quick, but with PostgreSQL it sometimes fails with `could not determine data type of parameter $1` when a parameter is `null`, and the generated SQL is harder for the database to optimise. Specifications avoid both.

### 2. Specifications in 2 minutes

A `Specification<T>` is a function "given the root entity and a query builder, return a condition". Your repository also extends `JpaSpecificationExecutor<T>` to get `findAll(spec, pageable)`.

```java
// library example
final class BookSpecs {
    private BookSpecs() {}

    static Specification<Book> titleContains(String text) {
        String pattern = "%" + text.toLowerCase() + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.get("title")), pattern);
    }

    static Specification<Book> inGenre(Long genreId) {
        return (root, query, cb) -> cb.equal(root.get("genre").get("id"), genreId);
    }

    static Specification<Book> publishedAfter(LocalDate date) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("publishedOn"), date);
    }
}

// service
List<Specification<Book>> parts = new ArrayList<>();
if (title != null)   parts.add(BookSpecs.titleContains(title));
if (genreId != null) parts.add(BookSpecs.inGenre(genreId));
if (after != null)   parts.add(BookSpecs.publishedAfter(after));

Page<Book> page = books.findAll(Specification.allOf(parts), pageable);   // empty list = no conditions
```

`root.get("title")` uses the **Java field name**. Typos fail at runtime — cover them with tests.

### 3. LIKE, case and escaping

- `LIKE 'abc%'` — `%` = any characters, `_` = exactly one character.
- Case-insensitive: compare `lower(column)` with a lower-cased pattern (PostgreSQL also has `ILIKE`, but JPA Criteria doesn't expose it).
- User input containing `%` or `_` must be **escaped**: replace `\` → `\\`, `%` → `\%`, `_` → `\_`, then use the `like(expr, pattern, '\\')` overload that declares the escape character.
- A pattern starting with `%` can't use a normal B-tree index → full table scan. Fine today; we'll fix it with a special index in Sprint 4.

### 4. Binding query parameters

Several optional parameters are cleanest as a small record:
```java
public record BookSearch(String title, Long genreId, LocalDate publishedAfter) {}

@GetMapping
public PageResponse<BookResponse> search(@Valid BookSearch criteria, Pageable pageable) { ... }
```
No `@RequestBody` → Spring binds **query parameters** into the record by name. You can put validation annotations on its components.

### 5. Whitelisting sort fields

`Pageable.getSort()` is a list of `Sort.Order`s; each has `getProperty()`. Check each against an allowed set before querying. Letting clients sort by any property is both an error source (500) and a performance risk (sorting by an unindexed column on a huge table).

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `Unable to locate Attribute with the given name [nmae]` | Typo in `root.get("…")`. |
| `could not determine data type of parameter $1` | Null parameter in a JPQL/native "optional filter" query. Switch to Specifications or don't pass nulls. |
| Searching "milk" misses "Oat MILK" | You lower-cased only one side of the comparison. |
| Search for `_` returns everything | Wildcards not escaped. |
| Price filter `maxPrice=2` misses a product priced exactly 2.00 | Used `lessThan` instead of `lessThanOrEqualTo`. |
| Sorting by `createdAt` fails but `name` works | The sort property must be the **Java field name** (`createdAt`), not the column (`created_at`). |

---

## Step-by-step guide (short)

1. Branch `feature/SM-014-product-search`.
2. Create a `ProductSearch` record for the filters (with validation), and the cross-field check for `minPrice <= maxPrice` (service check → 400 is fine).
3. Write the specifications one by one, each with its own integration test before moving to the next.
4. Add sort whitelisting.
5. Turn on SQL logging; run a combined search; paste the real SQL into your practice file.
6. Update the Postman collection with search examples.
7. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — "name OR sku contains q"</summary>

`cb.or(predicateA, predicateB)` combines two conditions with OR inside one specification.
</details>

<details>
<summary>Hint 2 — the active filter</summary>

"Only active" is just another specification that you add unless `includeInactive` is true.
</details>

<details>
<summary>Hint 3 — testing the escaping</summary>

Create two products: "Dark Chocolate 70% cocoa" and "Milk Chocolate". Search `q=0%`. Only the first must come back.
</details>

## Definition of done

Search, tests, SQL notes, Postman examples merged via PR. CI green.

## Self-check before opening the PR

- [ ] I didn't write one repository method per filter combination.
- [ ] Invalid sort → 400, not 500.
- [ ] Wildcards in user input are escaped.
- [ ] I read the SQL Hibernate actually ran.
