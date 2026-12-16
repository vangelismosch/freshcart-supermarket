# FreshCart: API

Base URL (local): `http://localhost:8080`
All bodies are JSON. Requests with a body need the header `Content-Type: application/json`.
Source of truth: the controllers (`*Controller.java`), request/response records, and the `throw`s in the services.
Rule: change an endpoint → update this file in the same PR.

Legend for errors:
- ✅ tested = there is a test for it
- `?` = not tested yet, behaviour is a best guess: check it in Postman and update this file

---

## Overview

| Method | URL                                 | Purpose                         | Success |
|--------|-------------------------------------|---------------------------------|---------|
| GET    | /api/v1/ping                        | is the app alive?               | 200     |
| GET    | /actuator/health                    | app + database health           | 200     |
| POST   | /api/v1/products                    | create a product                | 201     |
| GET    | /api/v1/products/{id}               | get one product                 | 200     |
| GET    | /api/v1/products                    | list products (paginated)       | 200     |
| PUT    | /api/v1/products/{id}               | replace a product's details     | 200     |
| PUT    | /api/v1/products/{id}/activate      | make a product active again     | 200     |
| DELETE | /api/v1/products/{id}               | soft delete (active = false)    | 204     |
| POST   | /api/v1/categories                  | create a category               | 201     |
| GET    | /api/v1/categories                  | list categories + product count | 200     |
| GET    | /api/v1/categories/{id}             | get one category + count        | 200     |
| PUT    | /api/v1/categories/{id}             | rename a category               | 200     |
| DELETE | /api/v1/categories/{id}             | delete an empty category        | 204     |

---

## Shared shapes

### ProductResponse

```json
{
  "id": 1,
  "sku": "DAI-MILK-1L",
  "name": "Fresh Milk 1L",
  "description": "Full fat",
  "price": 1.29,
  "unit": "LITRE",
  "active": true,
  "createdAt": "2026-12-15T17:42:10.123456Z",
  "UpdatedAt": "2026-12-15T17:42:10.123456Z",
  "categoryId": 1,
  "categoryName": "Dairy"
}
```

- `unit`: `PIECE` | `KG` | `LITRE`
- `description` can be `null`
- ⚠️ the record field is `UpdatedAt` (capital U), so the JSON key is probably `UpdatedAt` too: check in Postman (see Known gaps)

### PageResponse&lt;T&gt;

```json
{
  "content": [ /* T, T, … */ ],
  "page": 0,
  "size": 20,
  "totalElements": 42,
  "totalPages": 3
}
```

### CategoryResponse (after create)

```json
{ "id": 8, "name": "Frozen", "createdAt": "2026-12-15T17:42:10.123456Z" }
```

### CategorySummary (GETs)

```json
{ "id": 1, "name": "Dairy", "productCount": 3 }
```

- `productCount` counts **active** products only

### Error body (today)

Spring Boot's default error JSON, e.g.:

```json
{ "timestamp": "…", "status": 404, "error": "Not Found", "path": "/api/v1/products/999" }
```

The message from the `ResponseStatusException` is **not** included by default. SM-010 replaces this with Problem Details.

---

## Ping and health

### GET /api/v1/ping
Path params: –
Query params: –
Body: –

Success: **200**
```json
{ "status": "ok", "app": "freshcart" }
```
Errors: –  (✅ tested)

### GET /actuator/health
Success: **200** with `"status": "UP"` and details (database, disk…), because `show-details: always`.
Errors: **503** with `"status": "DOWN"` when e.g. the database is unreachable.

---

## Products

### POST /api/v1/products
Path params: –
Query params: –
Body:
```json
{
  "sku": "DAI-MILK-1L",        // string, required, max 32, unique
  "name": "Fresh Milk 1L",     // string, required, max 120
  "description": "Full fat",   // string, optional
  "price": 1.29,               // number, required, >= 0
  "unit": "LITRE",             // PIECE | KG | LITRE, required
  "categoryId": 1              // number, required, must exist
}
```

Success: **201 Created**
- Header: `Location: /api/v1/products/{id}`
- Body: ProductResponse (`active` is `true`)

Errors:
- **409**: SKU already exists (case-sensitive) ✅
- **400**: `categoryId` doesn't exist
- **400**: invalid JSON, or `unit` not one of the 3 values `?`
- **500**: missing required field, name/sku too long, negative price (the database refuses it, no validation yet → SM-013) `?`
- **500**: `categoryId` missing/null `?`

### GET /api/v1/products/{id}
Path params: `id` (number)
Query params: –
Body: –

Success: **200**, ProductResponse ✅
Errors:
- **404**: no product with that id ✅

Note: returns **inactive** products too (with `"active": false`).

### GET /api/v1/products
Path params: –
Query params (all optional):
- `page`: page number, starts at **0** (default 0)
- `size`: items per page (default **20**, max **100**: bigger values are capped to 100, not an error) ✅
- `sort`: e.g. `sort=price,desc` (default `name,asc`)

Body: –

Success: **200**, PageResponse&lt;ProductResponse&gt; ✅
- a page past the end → 200 with empty `content`

Errors:
- **500**: `sort` by a field that doesn't exist `?`

Note: lists **inactive** products too.

### PUT /api/v1/products/{id}
Replaces all editable fields (it's a PUT, so send them all). The SKU can't be changed.

Path params: `id` (number)
Query params: –
Body:
```json
{
  "name": "Fresh Milk 1L",
  "description": "Semi-skimmed",
  "price": 1.39,
  "unit": "LITRE",
  "categoryId": 1
}
```

Success: **200**, the updated ProductResponse ✅
Errors:
- **404**: no product with that id ✅ (checked **before** the category)
- **400**: `categoryId` doesn't exist
- **500**: missing required field / negative price `?` (→ SM-013)

### PUT /api/v1/products/{id}/activate
Path params: `id` (number)
Query params: –
Body: –

Success: **200**, ProductResponse with `"active": true` ✅
- idempotent: activating an active product is still 200

Errors:
- **404**: no product with that id

### DELETE /api/v1/products/{id}
**Soft delete**: sets `active = false`, the row stays.

Path params: `id` (number)
Query params: –
Body: –

Success: **204 No Content** ✅
- idempotent: deleting twice is 204 both times ✅

Errors:
- **404**: no product with that id ✅

---

## Categories

### POST /api/v1/categories
Path params: –
Query params: –
Body:
```json
{ "name": "Frozen" }    // string, required, max 60, unique ignoring case
```

Success: **201 Created** ✅
- Header: `Location: /api/v1/categories/{id}` ✅
- Body: CategoryResponse

Errors:
- **409**: a category with that name exists, ignoring case ("frozen" = "Frozen") ✅
- **500**: missing name or longer than 60 `?` (→ SM-013)

### GET /api/v1/categories
Path params: –
Query params: – (not paginated)
Body: –

Success: **200**, array of CategorySummary, sorted by name ✅
- `productCount` counts active products only: a category with only inactive products shows 0 ✅
- one SQL query for the whole list (LEFT JOIN + GROUP BY), no N+1

Errors: –

### GET /api/v1/categories/{id}
Path params: `id` (number)
Query params: –
Body: –

Success: **200**, CategorySummary ✅ (slice test)
Errors:
- **404**: no category with that id ✅ (slice test)

### PUT /api/v1/categories/{id}
Rename a category.

Path params: `id` (number)
Query params: –
Body:
```json
{ "name": "Frozen Food" }
```

Success: **200**, **no body** ✅

Errors:
- **404**: no category with that id ✅
- **409**: another category already has that name, ignoring case ✅
- **409**: the category is **Uncategorised** (protected) ✅
- **500**: missing name / longer than 60 `?`

Note: changing only the case of a name ("Dairy" → "dairy") also gives **409**, because the name check finds the category itself.

### DELETE /api/v1/categories/{id}
Path params: `id` (number)
Query params: –
Body: –

Success: **204 No Content** (category had no products) ✅

Errors:
- **404**: no category with that id ✅
- **409**: the category still has products, **active or inactive** (the foreign key counts every row) ✅
- **409**: the category is **Uncategorised** (protected) ✅

---

## Known gaps

To fix in later tickets, or as small clean-ups:

1. **No request validation**: missing/invalid fields reach the database and come back as **500**. → SM-013
2. **Error bodies don't explain the problem** (no message). → SM-010
3. **Placeholder error messages** in `CategoryService` ("Just to reason with you", "Kokoyefskis trans") → replace with real ones.
4. **`UpdatedAt`** in `ProductResponse` has a capital U → rename to `updatedAt` so the JSON key matches `createdAt`.
5. **Category PUT returns 200 with no body**: 204 would be the usual choice for "success, nothing to return".
6. **Lists include inactive products**: fine for managers, but members (Sprint 3) should only see active ones.
