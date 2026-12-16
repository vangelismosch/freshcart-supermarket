# FreshCart: database

Source of truth: `src/main/resources/db/migration` (V1–V3).
Picture: [erd.md](erd.md)
Rule: a new migration → update this file in the same PR.

Database: PostgreSQL 18 (Docker, see `compose.yaml`). Migrations: Flyway.
To check what's really there: open psql and run `\d <table>`.

---

## Tables

### stores

Purpose: the physical supermarkets. (Orders will point to a pickup store in Sprint 2.)
Created in: V1

| Column    | Type         | Null? | Default             | Notes                         |
|-----------|--------------|-------|---------------------|-------------------------------|
| id        | BIGINT       | no    | identity BY DEFAULT | PK                            |
| name      | VARCHAR(100) | no    | –                   | unique (case-sensitive)       |
| city      | VARCHAR(80)  | no    | –                   |                               |
| opened_on | DATE         | no    | –                   | a day, no time                |

Constraints:
- `stores_pkey`: PRIMARY KEY (id)
- `stores_name_key`: UNIQUE (name)
- NOT NULL on every column

Indexes:
- `stores_pkey` (automatic, from the PK)
- `stores_name_key` (automatic, from UNIQUE)

Seed data (V1): 3 stores (masoutis, AB, Lidl).

---

### products

Purpose: what the shop sells.
Created in: V2 (`category_id` added in V3)

| Column      | Type          | Null? | Default         | Notes                                     |
|-------------|---------------|-------|-----------------|-------------------------------------------|
| id          | BIGINT        | no    | identity ALWAYS | PK                                        |
| sku         | VARCHAR(32)   | no    | –               | unique (case-sensitive), business code    |
| name        | VARCHAR(120)  | no    | –               |                                           |
| description | TEXT          | yes   | –               | optional                                  |
| price       | NUMERIC(10,2) | no    | –               | CHECK price >= 0 · Java `BigDecimal`      |
| unit        | VARCHAR(16)   | no    | –               | CHECK in (PIECE, KG, LITRE) · Java `Unit` |
| active      | BOOLEAN       | no    | TRUE            | soft delete: false = hidden, not removed  |
| created_at  | TIMESTAMPTZ   | no    | – (set by app)  | Java `Instant`                            |
| updated_at  | TIMESTAMPTZ   | no    | – (set by app)  | Java `Instant`                            |
| category_id | BIGINT        | no    | –               | FK → categories.id                        |

Constraints:
- `products_pkey`: PRIMARY KEY (id)
- `products_sku_key`: UNIQUE (sku)
- `products_price_check`: CHECK (price >= 0)
- `products_unit_check`: CHECK (unit IN ('PIECE','KG','LITRE'))
- `fk_products_categories`: FOREIGN KEY (category_id) → categories (id)
- NOT NULL on every column except `description`

Indexes:
- `products_pkey` (automatic, from the PK)
- `products_sku_key` (automatic, from UNIQUE)
- `idx_products_category_id` (manual, V3): PostgreSQL does **not** index FK columns by itself

Seed data: none.

---

### categories

Purpose: groups products (Dairy, Bakery, …).
Created in: V3

| Column     | Type        | Null? | Default         | Notes                                 |
|------------|-------------|-------|-----------------|---------------------------------------|
| id         | BIGINT      | no    | identity ALWAYS | PK                                    |
| name       | VARCHAR(60) | no    | –               | unique **ignoring case**              |
| created_at | TIMESTAMPTZ | no    | now()           | default needed for the V3 raw INSERT  |

Constraints:
- `categories_pkey`: PRIMARY KEY (id)
- NOT NULL on every column
- uniqueness of `name` is enforced by an index (below), not a UNIQUE constraint

Indexes:
- `categories_pkey` (automatic, from the PK)
- `ux_categories_name_lower` (manual, V3): UNIQUE index on `lower(name)`, so "Dairy" and "dairy" count as the same

Seed data (V3, reference data the app needs): Dairy, Bakery, Fruit & Vegetables, Meat & Fish, Beverages, Household, **Uncategorised**.

---

## Relationships

### products → categories (many-to-one)

- **In words:** every product belongs to exactly one category. A category has zero or many products.
- **Link:** `products.category_id` → `categories.id` (`fk_products_categories`). The FK lives on the "many" side.
- **On delete:** no `ON DELETE` rule, so the default (NO ACTION) applies: the database **refuses** to delete a category that any product still points to. The FK knows nothing about `active`, so **inactive products block the delete too**.
- **How the app reacts:**
  - `DELETE /categories/{id}` checks `existsByCategoryId` first and returns **409** instead of letting the FK error become a 500.
  - Creating/updating a product with an unknown `categoryId` → the service can't find the category → **400**. The FK is the safety net behind it.
  - In Java: `Product.category` is `@ManyToOne(fetch = LAZY)` with `@JoinColumn(name = "category_id")`.

### stores

No relationships yet.

---

## Quirks and inconsistencies

Known differences, kept on purpose or waiting for a future migration:

1. **Identity style:** `stores.id` is `BY DEFAULT` (a client *could* send its own id), the others are `ALWAYS`. V1 is already applied, so changing it needs a new migration.
2. **Case sensitivity:** `categories.name` is unique ignoring case, but `stores.name` and `products.sku` are case-sensitive ("AB" and "ab" could both exist).
3. **Timestamps:** `categories.created_at` has a database default. `products.created_at/updated_at` don't, because the app sets them. A raw SQL `INSERT` into products must give both.
4. **Protected Uncategorised:** only the **app** protects it (no rename, no delete). The database itself would allow both via SQL.
5. **unit is text + CHECK**, not a PostgreSQL enum. Adding a unit = new migration changing the CHECK **and** a new value in the Java `Unit` enum.
6. **Soft delete:** the API never removes product rows; it sets `active = false`. Category product counts only count active products.

---

## Migration history

| Version | What it did                                                                                       |
|---------|---------------------------------------------------------------------------------------------------|
| V1      | Created `stores` + 3 seed stores                                                                  |
| V2      | Created `products` (CHECKs on price and unit, `active` for soft delete)                           |
| V3      | Created `categories` + 7 seed categories; added `products.category_id` (expand → backfill → contract), FK, FK index, case-insensitive unique name |
