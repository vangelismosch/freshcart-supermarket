# SM-011 · Schema design: users, carts, cart items and discounts

| Field | Value |
|---|---|
| **Task ID** | SM-011 |
| **Type** | Feature |
| **Title** | Design and migrate the tables for users, carts, cart items and discounts; prove the constraints with tests |
| **Estimated difficulty** | ●●●○○ (3/5) |
| **Builds on** | SM-008, SM-010 |

## User story

As the **FreshCart team**, we want **a well-designed schema for users, shopping carts and discounts before we write the business logic**, so that **the database itself protects us from invalid data (negative quantities, overlapping rules, orphan rows)**.

## Acceptance criteria

- [ ] `docs/erd.md` is extended with `users`, `carts`, `cart_items`, `discounts` **and** a *planned* (not yet migrated) `orders` / `order_items` pair. Show cardinalities.
- [ ] `docs/schema-decisions.md` explains, in a few sentences each, your choices for: delete behaviour of each FK (`CASCADE` vs `RESTRICT`), how discounts target "a product OR a category", and why `cart_items` has a unique constraint.
- [ ] Migration `V4__create_users_and_carts.sql`:
  - `users`: `id`, `email` (required, unique **case-insensitive**), `full_name` (required), `role` (required, `MANAGER` or `MEMBER` — CHECK), `created_at`.
  - `carts`: `id`, `user_id` (required, FK → users, **unique** — one cart per user), `created_at`, `updated_at`.
  - `cart_items`: `id`, `cart_id` (FK → carts, deleting a cart deletes its items), `product_id` (FK → products, a product with cart items **cannot** be deleted), `quantity` (integer **1–99**), `added_at`; the pair (`cart_id`, `product_id`) is **unique**.
- [ ] Migration `V5__create_discounts.sql`:
  - `discounts`: `id`, `product_id` (nullable FK), `category_id` (nullable FK), **exactly one** of the two must be set (CHECK), `percent_off` `NUMERIC(5,2)` with `0 < percent_off <= 90`, `starts_at`, `ends_at` (both `TIMESTAMPTZ`, required, `ends_at > starts_at`), `members_only` (boolean, default false), `created_at`.
- [ ] Every FK column has an index.
- [ ] Test class `SchemaConstraintsTest` proves, using `JdbcClient` with raw SQL, that the DB **rejects**: duplicate email in different case; second cart for the same user; quantity 0 and 100; duplicate (cart, product) pair; discount with both product and category; discount with neither; `percent_off` of 95; `ends_at` before `starts_at`. One test per rule.
- [ ] `docs/sql-practice/SM-011.sql` contains the 5 practice queries from the step-by-step guide, each with a comment.
- [ ] No Java entities or endpoints for these tables yet (they come in Sprint 2).
- [ ] CI green.

---

## Lesson

### 1. A schema design checklist

For every table ask:
1. **What identifies a row?** (primary key; any natural unique key like email/SKU?)
2. **Which columns are required?** (`NOT NULL` by default; nullable only with a reason)
3. **What values are valid?** (`CHECK` constraints for ranges/enums)
4. **How does it relate to others?** (FK + index; one-to-one = FK + UNIQUE)
5. **What happens on delete of the parent?** (see 3 below)
6. **Which types?** `BIGINT` ids, `NUMERIC` money, `TIMESTAMPTZ` for moments in time, `DATE` for calendar days, `TEXT`/`VARCHAR(n)` for strings, `BOOLEAN NOT NULL DEFAULT …` for flags.

### 2. Many-to-many with extra data: the "association table"

A cart contains many products; a product is in many carts → many-to-many. The join table `cart_items` also carries **its own data** (quantity), which makes it a real entity, not just a link.

```
users 1 ──── 1 carts 1 ──── * cart_items * ──── 1 products
```

A `UNIQUE (cart_id, product_id)` stops "two lines of milk" in one cart — adding milk again should **increase quantity** (business logic in SM-015), and the DB backs that up.

### 3. `ON DELETE` behaviour

| Option | Deleting the parent… | Use when… |
|---|---|---|
| `NO ACTION` / `RESTRICT` (default) | is **refused** while children exist | children are valuable on their own (order lines → products) |
| `CASCADE` | deletes the children too | children make no sense without the parent (cart items without a cart) |
| `SET NULL` | sets the FK to NULL | the link is optional |

### 4. CHECK constraints that involve several columns

```sql
-- library example: a fine applies to EITHER a loan OR a lost-book report, never both
CHECK (num_nonnulls(loan_id, lost_report_id) = 1)

-- a reading-challenge must end after it starts
CHECK (ends_on > starts_on)

-- a rating from 1 to 5
CHECK (stars BETWEEN 1 AND 5)
```
`num_nonnulls(...)` is a PostgreSQL function that counts the non-null arguments.

### 5. Time: `TIMESTAMPTZ` vs `TIMESTAMP` vs `DATE`

- `TIMESTAMPTZ` stores an **absolute moment** (internally UTC). Use it for "when did this happen / when does a discount start". Maps to Java `Instant`/`OffsetDateTime`.
- `TIMESTAMP` (without time zone) is a wall-clock reading with no zone — ambiguous; avoid for events.
- `DATE` is a calendar day (`opened_on`, birthdays). Maps to `LocalDate`.

### 6. `JdbcClient` — raw SQL from Java

`JdbcClient` (Spring Framework 6.1+) is a small fluent API over JDBC. Spring Boot auto-configures it when you have a DataSource (you do). You'll use it heavily in SM-019; here it's perfect for testing constraints without entities:

```java
@SpringBootTest
@Transactional
class LoanConstraintsTest {

    @Autowired JdbcClient jdbc;

    @Test
    void loanMustLastAtLeastOneDay() {
        Long bookId = jdbc.sql("INSERT INTO books (isbn, title, created_at) VALUES ('x-1', 'T', now()) RETURNING id")
                          .query(Long.class).single();

        assertThatThrownBy(() ->
                jdbc.sql("INSERT INTO loans (book_id, days) VALUES (:bookId, 0)")
                    .param("bookId", bookId)
                    .update())
            .isInstanceOf(DataIntegrityViolationException.class);
    }
}
```

- `RETURNING id` makes an INSERT give back the generated id.
- Spring translates PostgreSQL errors into its own exception hierarchy; constraint violations become `DataIntegrityViolationException`.

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| `ERROR: current transaction is aborted, commands ignored until end of transaction block` | In PostgreSQL, after **one** failed statement the whole transaction is unusable. Put each "this must fail" insert as the **last** statement of its own test. |
| Test expects an exception but the insert succeeds | The constraint is missing or wrong — that's exactly what the test is for! Check with `\d table` in psql. |
| `there is no unique or exclusion constraint matching the ON CONFLICT specification` | (If you experiment with upserts) the column list in `ON CONFLICT (…)` must match a unique constraint exactly. |
| `syntax error at or near "CHECK"` | A table-level CHECK must be separated by a comma from the previous column, e.g. `…, CHECK (a < b)`. |
| Case-insensitive email uniqueness doesn't work | You used `UNIQUE(email)` instead of a unique index on `lower(email)`. |

---

## Step-by-step guide

1. Branch `feature/SM-011-schema-users-carts-discounts`.
2. **Design on paper (or Mermaid) first.** Draw the ERD including the *planned* orders tables: an order belongs to a user and a pickup store; an order line belongs to an order and a product and must **copy the price at the time of purchase** (why? write it in `schema-decisions.md`).
3. Write V4, start the app. ✅ `\d cart_items` shows the FKs with their `ON DELETE` rules, the unique constraint and the CHECK.
4. Write V5. ✅ `\d discounts` shows all four CHECK constraints.
5. **SQL practice** — insert a few users, a cart, items and discounts **by hand in psql** (inside `BEGIN; … ROLLBACK;` if you want to keep the DB clean), then write and save:
   1. All cart lines of one user with product name, unit price, quantity and line total (`price * quantity`).
   2. The total value of each cart (`SUM`), with the owner's email.
   3. All discounts that are active **right now** (`now()` between start and end), with the product **or** category name (hint: two `LEFT JOIN`s and `COALESCE`).
   4. Products that are in **no** cart at all.
   5. Delete a cart and show that its items are gone (cascade) — then try deleting a product that is in a cart and copy the error message.
6. Write `SchemaConstraintsTest` (one test per rule). Use small helper methods to insert a user/product/cart so each test stays short.
   ✅ Temporarily remove one CHECK from your migration (locally, after `down -v`) and watch the matching test fail. Put it back.
7. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — one cart per user</summary>

A one-to-one relationship is a normal FK plus a `UNIQUE` constraint on that FK column.
</details>

<details>
<summary>Hint 2 — practice query 3 (product OR category name)</summary>

`LEFT JOIN products p ON p.id = d.product_id LEFT JOIN categories c ON c.id = d.category_id`, then `COALESCE(p.name, c.name) AS target_name`.
</details>

<details>
<summary>Hint 3 — practice query 4 (products in no cart)</summary>

Two classic patterns: `LEFT JOIN cart_items ci ON … WHERE ci.id IS NULL`, or `WHERE NOT EXISTS (SELECT 1 FROM cart_items ci WHERE ci.product_id = p.id)`. Try both and compare the results.
</details>

<details>
<summary>Hint 4 — inserting a user in tests</summary>

Use a unique email per test (e.g. include a random UUID) so tests never collide with each other or with data already in your local DB.
</details>

## Definition of done

Migrations, ERD, decisions doc, SQL practice and constraint tests merged via PR. CI green.

## Self-check before opening the PR

- [ ] Every FK column is indexed.
- [ ] I chose `CASCADE` only where children are meaningless without the parent.
- [ ] Each constraint has a test that would fail without it.
- [ ] I can explain why order lines copy the product price.
