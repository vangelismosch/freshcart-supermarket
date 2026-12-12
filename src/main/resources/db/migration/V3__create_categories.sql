-- =====================================================================
-- V3__create_categories.sql
-- Feature: every product belongs to exactly one category.
-- Relationship: one category → many products (one-to-many).
--   The link (foreign key) lives on the "many" side: products.category_id.
-- Pattern used: EXPAND → BACKFILL → CONTRACT (safe for tables that
--   already contain rows).
-- Flyway runs this file ONCE per database. Never edit it after it is merged:
--   later changes go into a new file (V4, V5, …).
-- =====================================================================


-- ---------------------------------------------------------------------
-- 1) The new table
-- ---------------------------------------------------------------------
CREATE TABLE categories (
    -- BIGINT                         : 64-bit whole number (Java: Long)
    -- GENERATED ALWAYS AS IDENTITY   : the database picks the id, never the client
    --                                  (BY DEFAULT would allow manual ids → future collisions)
    -- PRIMARY KEY                    : unique + not null + automatically indexed
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- VARCHAR(60)  : text, max 60 characters
    -- NOT NULL     : required
    -- (uniqueness is added below, case-insensitively, with an index)
    name        VARCHAR(60) NOT NULL,

    -- TIMESTAMPTZ   : a moment in time (stored as UTC) → Java: Instant
    -- DEFAULT now() : if an INSERT doesn't provide a value, use "now".
    --                 Needed for the raw-SQL INSERT below (no Hibernate here);
    --                 JPA inserts still use @CreationTimestamp.
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);


-- ---------------------------------------------------------------------
-- 2) Reference data: the categories the shop starts with.
--    Real data the app needs (not test data), so it belongs in a migration.
--    Syntax: one pair of brackets = one row. Text uses 'single quotes'
--    ("double quotes" would mean a column/table name in PostgreSQL).
-- ---------------------------------------------------------------------
INSERT INTO categories (name) VALUES
    ('Dairy'),
    ('Bakery'),
    ('Fruit & Vegetables'),
    ('Meat & Fish'),
    ('Beverages'),
    ('Household'),          -- ⚠️ AC spelling: "Household" (not "Households")
    ('Uncategorised');      -- safe default for products that existed before V3


-- ---------------------------------------------------------------------
-- 3) EXPAND: add the new column as NULLABLE.
--    The table may already contain products. A NOT NULL column can't be
--    added to existing rows (what value would they get?), so first allow NULL.
-- ---------------------------------------------------------------------
ALTER TABLE products ADD COLUMN category_id BIGINT;


-- ---------------------------------------------------------------------
-- 4) BACKFILL: give every EXISTING product a valid value.
--    The subquery (SELECT … ) looks up the id of 'Uncategorised', so we never
--    hard-code an id (ids can differ between databases).
--    On an empty table (CI, fresh databases) this updates 0 rows: harmless.
-- ---------------------------------------------------------------------
UPDATE products
SET category_id = (SELECT id FROM categories WHERE name = 'Uncategorised');


-- ---------------------------------------------------------------------
-- 5) CONTRACT: now that every row has a value, enforce the rules.
-- ---------------------------------------------------------------------

-- 5a) Every product MUST have a category from now on.
ALTER TABLE products ALTER COLUMN category_id SET NOT NULL;

-- 5b) FOREIGN KEY: category_id must match an existing categories.id.
--     The database will now REFUSE:
--       - a product pointing to a category that doesn't exist (e.g. 999)
--       - deleting a category that still has products
--     Constraint name convention: fk_<table>_<referenced table>
--     (the name appears in error messages, so make it readable)
ALTER TABLE products
    ADD CONSTRAINT fk_products_categories
    FOREIGN KEY (category_id) REFERENCES categories (id);


-- ---------------------------------------------------------------------
-- 6) INDEXES: lookup structures so PostgreSQL can jump to rows instead of
--    reading the whole table (like the index at the back of a book).
-- ---------------------------------------------------------------------

-- 6a) Index on the FOREIGN KEY column.
--     PostgreSQL creates indexes automatically for PRIMARY KEY and UNIQUE,
--     but NOT for foreign keys. Rule: every FK column gets an index.
--     Speeds up "all products in category X" and checks when deleting a category.
--     ⚠️ Must be on products(category_id), not categories(id), which the PK
--        already indexes.
CREATE INDEX idx_products_category_id ON products (category_id);

-- 6b) Case-insensitive uniqueness for category names.
--     UNIQUE(name) would treat 'Dairy' and 'dairy' as different.
--     A UNIQUE index on the EXPRESSION lower(name) blocks both.
--     Naming convention: ux_ = unique index.
CREATE UNIQUE INDEX ux_categories_name_lower ON categories (lower(name));