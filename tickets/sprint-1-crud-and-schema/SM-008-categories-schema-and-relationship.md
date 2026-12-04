# SM-008 · Product categories: schema design and your first relationship

| Field | Value |
|---|---|
| **Task ID** | SM-008 |
| **Type** | Feature |
| **Title** | Add a `categories` table, link every product to one category, migrate existing data safely |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-005, SM-006, SM-007 |

## User story

As a **member**, I want **products to be grouped into categories like Dairy, Bakery or Beverages**, so that **I can browse the shop the way I walk through a supermarket**.

## Acceptance criteria

- [ ] Migration `V3__create_categories.sql`:
  - creates `categories(id, name, created_at)` — `name` is required, max 60 chars, **unique ignoring case** (`Dairy` and `dairy` can't both exist);
  - inserts these categories: `Dairy`, `Bakery`, `Fruit & Vegetables`, `Meat & Fish`, `Beverages`, `Household`, `Uncategorised`;
  - adds `products.category_id` with a **foreign key** to `categories(id)`;
  - assigns every **existing** product to `Uncategorised`;
  - makes `category_id` **NOT NULL** after the backfill;
  - creates an **index** on `products.category_id`.
- [ ] The migration runs successfully on a database that **already has products** (test this — see step-by-step).
- [ ] `Product` has a `@ManyToOne(fetch = FetchType.LAZY)` relation to a new `Category` entity.
- [ ] `POST /api/v1/products` and `PUT /api/v1/products/{id}` now require `categoryId`. An unknown `categoryId` → **400 Bad Request** with message "Category 999 does not exist".
- [ ] `ProductResponse` now contains `categoryId` and `categoryName`.
- [ ] `docs/erd.md` contains a Mermaid ER diagram of `stores`, `categories`, `products`.
- [ ] Existing tests are updated; new tests cover the unknown-category case and the category fields in the response.
- [ ] CI green.

---

## Lesson

### 1. Thinking in tables: entities, relationships, cardinality

Before writing SQL, ask: *"How many of B can one A have, and vice versa?"*

| Relationship | Example | How to store it |
|---|---|---|
| one-to-many | one category → many products | FK column on the **"many"** side (`products.category_id`) |
| one-to-one | one user → one cart | FK + `UNIQUE` on one side |
| many-to-many | carts ↔ products | a **join table** in between (`cart_items`) — SM-011 |

An **ER diagram** (Entity–Relationship) draws this. Mermaid syntax works directly in GitHub Markdown:

````markdown
```mermaid
erDiagram
    AUTHOR ||--o{ BOOK : writes
    AUTHOR {
        bigint id PK
        varchar name
    }
    BOOK {
        bigint id PK
        bigint author_id FK
        varchar title
    }
```
````
`||--o{` reads as "exactly one … zero or many".

### 2. Why a separate table instead of a `category` text column? (Normalisation)

If products had `category VARCHAR`, then renaming "Fruit & Veg" means updating thousands of rows, and typos create fake categories ("Diary"). Storing each fact **once** and referencing it by id is called **normalisation**. The FK guarantees every product points to a real category.

### 3. Foreign keys and indexes

```sql
ALTER TABLE books ADD COLUMN author_id BIGINT REFERENCES authors(id);
```
- The DB now refuses `author_id = 999` if author 999 doesn't exist, and refuses to delete an author who still has books (default `ON DELETE NO ACTION`).
- ⚠️ PostgreSQL **does not** create an index on FK columns automatically. Without one, "all books of author 5" scans the whole table. Add it yourself: `CREATE INDEX idx_books_author_id ON books(author_id);`

### 4. Migrating existing data safely (expand → backfill → contract)

You can't add a `NOT NULL` column to a table with rows — what value would existing rows get? The safe recipe:

```
1. EXPAND    add the column as NULLABLE
2. BACKFILL  UPDATE existing rows with a sensible value
3. CONTRACT  ALTER COLUMN … SET NOT NULL (and add the FK, index)
```

Library example:
```sql
INSERT INTO authors (name) VALUES ('Unknown author');

ALTER TABLE books ADD COLUMN author_id BIGINT;

UPDATE books
SET author_id = (SELECT id FROM authors WHERE name = 'Unknown author');

ALTER TABLE books ALTER COLUMN author_id SET NOT NULL;
ALTER TABLE books ADD CONSTRAINT fk_books_author FOREIGN KEY (author_id) REFERENCES authors(id);
CREATE INDEX idx_books_author_id ON books(author_id);
```

### 5. Case-insensitive uniqueness

`UNIQUE(name)` treats `Dairy` and `dairy` as different. A **unique index on an expression** fixes that:
```sql
CREATE UNIQUE INDEX ux_authors_name_lower ON authors (lower(name));
```

### 6. `@ManyToOne` and lazy loading

```java
@ManyToOne(fetch = FetchType.LAZY, optional = false)
@JoinColumn(name = "author_id")
private Author author;
```

- **LAZY**: when Hibernate loads a book, it doesn't load the author yet. It puts a **proxy** (a placeholder object) there. The author's SELECT runs only when you first call a method like `book.getAuthor().getName()`.
- The default for `@ManyToOne` is EAGER, which loads related rows you often don't need. Use LAZY everywhere and load what you need explicitly (Sprint 4 goes deep on this).

**The catch:** a lazy proxy can only load **while the transaction/session is open**. Since we set `open-in-view: false`, the session closes when the service method returns. So **map entities to DTOs inside the `@Transactional` service method**. If you map in the controller, you'll meet `LazyInitializationException`.

### 7. Getting a reference without a query

To set a relation you need an `Author` object. Two options:
- `authors.findById(id).orElseThrow(...)` — runs a SELECT, lets you return a nice error if it doesn't exist. ✅ Use this here.
- `authors.getReferenceById(id)` — returns a proxy without querying. Faster, but you only find out the id was wrong when the INSERT fails with an FK violation.

### Worked example (library: books get an author)

```java
@Entity
@Table(name = "authors")
public class Author {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 120)
    private String name;
    protected Author() {}
    // getters
}

// in BookService.create(...)
Author author = authors.findById(req.authorId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                                       "Author " + req.authorId() + " does not exist"));
Book book = new Book(req.isbn(), req.title(), author);
...
return BookResponse.from(saved);   // still inside the transaction → author.getName() works
```

Why 400 and not 404 here? The URL (`POST /books`) exists; the **request body** contains a bad reference. 404 is for "the resource in the URL doesn't exist".

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Migration fails: `column "category_id" of relation "products" contains null values` | You set NOT NULL before (or without) the backfill. |
| Migration works on your empty test DB but fails in a colleague's DB | You only tested on empty tables. Always test migrations on a DB with data. |
| `could not initialize proxy [...Category#3] - no Session` (`LazyInitializationException`) | You accessed `product.getCategory().getName()` outside the transaction — usually mapping to DTO in the controller. |
| `Schema-validation: missing column [category_id]` | Entity has the relation but migration V3 hasn't run (or failed). |
| `500` with `violates foreign key constraint` on create | You used `getReferenceById` with an unknown id, or skipped the existence check. |
| `duplicate key value violates unique constraint "ux_categories_name_lower"` while inserting seeds | Two seed names differ only in case, or V3 ran twice on a dirty DB. |

---

## Step-by-step guide

1. Branch `feature/SM-008-categories`.
2. **Make sure you have existing products in your local DB** (create 3–4 via the API). This is your realistic migration test.
3. **Design first:** write `docs/erd.md` with the Mermaid diagram (stores, categories, products). Preview it on GitHub or in VS Code with a Mermaid extension.
4. **Write V3** following expand → backfill → contract. Start the app.
   ✅ *Check:* Flyway applies V3. In psql: `SELECT p.name, c.name FROM products p JOIN categories c ON c.id = p.category_id;` → all existing products show `Uncategorised`. Try `INSERT INTO categories(name, created_at) VALUES ('dairy', now());` → fails (case-insensitive unique).
5. **Write a JOIN by hand** (save in `docs/sql-practice/SM-008.sql`): count products per category, including categories with **zero** products. (Hint below.)
6. **Create `Category` entity + `CategoryRepository`.** Add the `@ManyToOne` to `Product`.
   ✅ *Check:* app starts (schema validation passes).
7. **Update requests/responses/service** for `categoryId` / `categoryName`. Return 400 for unknown categories.
8. **Update tests.** Existing create tests now need a `categoryId` — look up a seeded category in the test (e.g. via the repository) rather than hard-coding id `1`.
9. **Experiment (5 minutes):** temporarily move the DTO mapping into the controller and call `GET /products/{id}`. Read the `LazyInitializationException`. Move it back. Now you'll recognise it forever.
10. PR → CI ✔ → merge. *Note:* CI starts with an empty DB, so V3's backfill does nothing there — that's why step 2 matters.

## Hints

<details>
<summary>Hint 1 — counting products per category including empty ones</summary>

An inner `JOIN` drops categories without products. Which join keeps **all rows from the left table** even without a match? And what does `COUNT(p.id)` return when `p.id` is NULL, compared to `COUNT(*)`?
</details>

<details>
<summary>Hint 2 — backfill statement</summary>

You can use a subquery in `UPDATE … SET column = (SELECT id FROM categories WHERE name = 'Uncategorised')`.
</details>

<details>
<summary>Hint 3 — finding a category id in tests</summary>

`categoryRepository.findAll()` and pick one by name, or add a derived query `Optional<Category> findByNameIgnoreCase(String name)` — you'll want it again in SM-009.
</details>

## Definition of done

- V3, entities, API changes, ERD and tests merged via PR. CI green.
- PR description includes a "Migration notes" section: what happens to existing products.

## Self-check before opening the PR

- [ ] I ran V3 against a DB that already had products.
- [ ] `products.category_id` has an index.
- [ ] Entity → DTO mapping happens inside the `@Transactional` service method.
- [ ] My ERD matches the real tables.
- [ ] I can explain LAZY vs EAGER and when `LazyInitializationException` happens.
