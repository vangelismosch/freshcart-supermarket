# FreshCart: database schema (ERD)

Current schema after migrations **V1–V3**.

```mermaid
erDiagram
    CATEGORIES ||--o{ PRODUCTS : contains

    STORES {
        bigint      id         PK
        varchar     name       UK "max 100, required"
        varchar     city          "max 80, required"
        date        opened_on     "required"
    }

    CATEGORIES {
        bigint      id         PK
        varchar     name       UK "max 60, unique ignoring case"
        timestamptz created_at    "default now()"
    }

    PRODUCTS {
        bigint      id          PK
        varchar     sku         UK "max 32, required"
        varchar     name           "max 120, required"
        text        description    "optional"
        numeric     price          "10,2 · CHECK price >= 0"
        varchar     unit           "PIECE | KG | LITRE"
        boolean     active         "default true (soft delete)"
        timestamptz created_at
        timestamptz updated_at
        bigint      category_id FK "required → categories.id"
    }
```

## Relationships

| From | To | Type | Notes |
|---|---|---|---|
| `products.category_id` | `categories.id` | many-to-one | every product belongs to exactly one category; a category can have zero or many products. FK is indexed (`idx_products_category_id`). |

`stores` has no relationships yet. Orders will reference it in Sprint 2 (pickup store).

## Migration notes

- **V3** added `products.category_id` with expand → backfill → contract: products that existed before V3 were assigned to **Uncategorised**, then the column was made `NOT NULL` and given a foreign key.
- Category names are unique **ignoring case** (`ux_categories_name_lower` on `lower(name)`).