# SM-007 · Update and deactivate a product

| Field | Value |
|---|---|
| **Task ID** | SM-007 |
| **Type** | Feature |
| **Title** | `PUT /api/v1/products/{id}` and soft-delete with `DELETE /api/v1/products/{id}` |
| **Estimated difficulty** | ●●○○○ (2/5) |
| **Builds on** | SM-005, SM-006 |

## User story

As a **store manager**, I want **to change a product's name, description, price or unit, and to take a product off sale**, so that **the catalogue stays correct without losing the history of products that were sold in the past**.

## Acceptance criteria

- [ ] `PUT /api/v1/products/{id}` with body `{ "name", "description", "price", "unit" }` updates those fields and returns **200** with the updated `ProductResponse`.
  - The **SKU cannot be changed** (it is not part of the update body).
  - `updatedAt` changes; `createdAt` does not.
- [ ] `PUT` on an unknown id → **404**.
- [ ] `DELETE /api/v1/products/{id}` does **not** remove the row. It sets `active = false` and returns **204 No Content**.
- [ ] Calling `DELETE` twice on the same product still returns **204** (idempotent).
- [ ] `DELETE` on an unknown id → **404**.
- [ ] `PUT /api/v1/products/{id}/activate` sets `active = true` again and returns 200. *(Managers make mistakes too.)*
- [ ] The update is done **without calling `repository.save(...)`** (use JPA dirty checking — see lesson).
- [ ] Tests: integration tests for update (fields + `updatedAt` changed), soft delete (row still exists, `active=false`), idempotent delete, and 404s.
- [ ] CI green.

---

## Lesson

### 1. HTTP methods: PUT vs PATCH vs DELETE

| Method | Meaning | Idempotent?* |
|---|---|---|
| `POST` | create something new | no — two calls create two things |
| `PUT` | **replace** the editable state of a resource | yes |
| `PATCH` | change **some** fields | not necessarily |
| `DELETE` | remove (or, for us, deactivate) | yes |

\* **Idempotent** = doing it once or ten times leaves the server in the same state. Clients and proxies may retry idempotent requests safely when a network call times out.

We use `PUT` with all editable fields required — simpler than PATCH and clear for clients.

### 2. Soft delete

A **hard delete** (`DELETE FROM products`) removes the row forever. A **soft delete** flips a flag (`active = false`). Why soft delete here?

- In Sprint 2, **orders will reference products**. You can't delete a product that appears on last month's receipts — and you wouldn't want to.
- Managers can undo mistakes.

Cost: every "list products for members" query must remember to filter `active = true` (SM-014 will).

### 3. The JPA persistence context and dirty checking

Inside a `@Transactional` method, entities you load are **managed**: Hibernate keeps a snapshot of how they looked when loaded. When the transaction commits, it compares ("dirty checking") and automatically sends `UPDATE` statements for anything that changed.

```
@Transactional method starts
   book = findById(7)          → SELECT …     (Hibernate stores a snapshot)
   book.rename("New title")    → only Java memory changes
method returns → commit
   Hibernate compares book vs snapshot → UPDATE books SET title=?, updated_at=? WHERE id=7
```

So: **no `save()` needed for updates of loaded entities**. `save()` is for *new* entities.

### 4. Behaviour methods instead of setters

Instead of 4 setters called from the service, give the entity methods that describe **business actions**:

```java
public void changeDetails(String title, BookFormat format, BigDecimal replacementCost) { ... }
public void withdraw() { this.available = false; }
```

The entity then protects its own rules (e.g. later: "price can't be negative") in one place.

### 5. 204 No Content

For a successful action with nothing to return: `ResponseEntity.noContent().build()` — or annotate the method with `@ResponseStatus(HttpStatus.NO_CONTENT)` and return `void`.

### Worked example (library: update a book & withdraw it from circulation)

```java
// in Book entity
public void changeDetails(String title, BookFormat format, BigDecimal replacementCost) {
    this.title = title;
    this.format = format;
    this.replacementCost = replacementCost;
}

public void withdraw() {
    this.available = false;
}

// in BookService
@Transactional
public BookResponse update(Long id, UpdateBookRequest req) {
    Book book = findOrThrow(id);                 // managed entity
    book.changeDetails(req.title(), req.format(), req.replacementCost());
    return BookResponse.from(book);              // no save() — dirty checking does the UPDATE
}

@Transactional
public void withdraw(Long id) {
    findOrThrow(id).withdraw();                  // calling it twice is harmless → idempotent
}

// in BookController
@DeleteMapping("/{id}")
@ResponseStatus(HttpStatus.NO_CONTENT)
public void withdraw(@PathVariable Long id) {
    bookService.withdraw(id);
}
```

Testing `updatedAt` changed: read the value before the update, call PUT, read again, and assert `isAfter(...)`. Because the test transaction is the same one that the request runs in when you use `@Transactional` on the test, you may need `entityManager.flush()` before reading values from the DB. Simpler: compare the `updatedAt` values from the two **JSON responses** (create vs. update).

### Common mistakes (error → cause)

| You see… | Usually because… |
|---|---|
| Update returns 200 but the DB doesn't change | Service method lacks `@Transactional` → entity isn't managed → no dirty checking. (Or you called a `private` `@Transactional` method — Spring can only intercept **public** methods called **from another bean**.) |
| `updatedAt` equals `createdAt` after update | Timestamp field missing `@UpdateTimestamp`, or the test compares values within the same transaction before a flush happened. |
| `405 Method Not Allowed` | You sent `PUT` to a path that only has a `@GetMapping` — check the mapping annotations. |
| Second `DELETE` returns 404 | Your service filters out inactive products when looking up by id. For admin operations, look up regardless of `active`. |
| `createdAt` changes on update | Missing `updatable = false` on the column, or you replaced the whole entity instead of modifying it. |

---

## Step-by-step guide

1. Branch `feature/SM-007-update-deactivate-product`.
2. Add behaviour methods to `Product`: one to change details, one to deactivate, one to activate.
3. Add `UpdateProductRequest` (no `sku`!), service `update`, `deactivate`, `activate` methods, and the three endpoints.
   ✅ *Check (manual):* create a product, PUT a new price → response shows new price and a newer `updatedAt`. In psql: `SELECT price, active, created_at, updated_at FROM products WHERE id = …;`
4. DELETE it → 204. psql: the row still exists with `active = f`. DELETE again → 204.
5. Turn on SQL logging temporarily to *see* dirty checking: in `application.yaml` set `logging.level.org.hibernate.SQL: debug`. Call PUT and find the `update products set ...` line in the log. (Turn it off again or keep it only for local dev.)
6. Write the integration tests listed in the acceptance criteria.
7. **Git corner — keeping your branch up to date.** If `main` moved on while you worked:
   ```bash
   git fetch origin
   git rebase origin/main        # replay your commits on top of the latest main
   # if there's a conflict: fix the files, then
   git add <file> && git rebase --continue
   git push --force-with-lease   # needed after a rebase; never on main!
   ```
   ✅ *Check:* `git log --oneline --graph -10` shows your commits on top of main's latest commit.
8. PR → CI ✔ → merge.

## Hints

<details>
<summary>Hint 1 — reusing "find or 404"</summary>

You now need the "load product or throw 404" logic in several service methods. Extract a small `private Product findOrThrow(Long id)` helper.
</details>

<details>
<summary>Hint 2 — testing that the row still exists after DELETE</summary>

Inject the repository in the test and call `findById(id)` after the DELETE request: it should be present, and `isActive()` should be false.
</details>

<details>
<summary>Hint 3 — "my update test can't see the new updatedAt"</summary>

With `@Transactional` on the test, the request and your assertions share one transaction. Hibernate may not have sent the UPDATE yet. Compare the values from the JSON responses instead, or call `entityManager.flush()` before reading.
</details>

## Definition of done

- Update, deactivate, activate endpoints + tests merged via PR. CI green.
- PR description explains *why* delete is a soft delete.

## Self-check before opening the PR

- [ ] I don't call `save()` in the update path.
- [ ] SKU can't be changed through the API.
- [ ] DELETE twice → 204 both times.
- [ ] I can explain "dirty checking" and "idempotent" in my own words.
